package fr.miage.suivicandidatures.cv;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonCreator;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import fr.miage.suivicandidatures.cv.PromptAmeliorationsCv.Champ;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
class AmeliorationsCv {

	private static final int MAX_PROPOSITIONS = 15;
	private static final String CONSIGNES_PROPOSITIONS = PromptAmeliorationsCv.relecture(MAX_PROPOSITIONS);
	private static final Pattern NOMBRE = Pattern.compile(
			"(?:(?<valeur>(?:(?<![\\p{L}\\p{N}])[+−-])?\\p{Nd}++(?:\\h++\\p{Nd}{3}(?!\\p{Nd}))*+"
					+ "(?:[.,]\\p{Nd}++)*+)|\\[nombre\\])(?<unite>\\h*%)?");
	private static final Pattern ESPACES_HORIZONTAUX = Pattern.compile("\\h");

	private final AssistantIa assistant;
	private final JsonMapper json;

	AmeliorationsCv(AssistantIa assistant, JsonMapper json) {
		this.assistant = assistant;
		this.json = json;
	}

	Propositions proposer(Cv cv) {
		JsonNode contenu = json.valueToTree(cv.getContenu());
		JsonNode propositions = demander(CONSIGNES_PROPOSITIONS,
				Map.of("langue", cv.getLangue(), "contenu", contenu)).path("propositions");
		if (!propositions.isArray()) {
			throw reponseIllisible();
		}

		Set<String> nombres = nombresDuCv(contenu);
		List<Proposition> retenues = new ArrayList<>();
		for (JsonNode proposition : propositions) {
			String chemin = proposition.path("chemin").stringValue(null);
			if (Champ.pourChemin(chemin) == null) {
				continue;
			}
			String avant = valeurActuelle(contenu, chemin);
			if (avant == null || !avant.equals(proposition.path("avant").stringValue(null))) {
				continue;
			}
			String apres = remplacerNombresInconnus(proposition.path("apres").stringValue(""), nombres);
			if (!ContenuCv.sansEspacesAuxBords(apres).isEmpty() && !apres.equals(avant)) {
				retenues.add(new Proposition(chemin, avant, apres, proposition.path("raison").stringValue("")));
				if (retenues.size() == MAX_PROPOSITIONS) {
					break;
				}
			}
		}
		return new Propositions(List.copyOf(retenues));
	}

	Reformulation reformuler(Cv cv, DemandeReformulation demande) {
		JsonNode contenu = json.valueToTree(cv.getContenu());
		Champ champ = Champ.pourChemin(demande.chemin());
		String avant = champ == null ? null : valeurActuelle(contenu, demande.chemin());
		if (avant == null || !avant.equals(demande.avant())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Le champ à reformuler est introuvable ou son texte a changé.");
		}

		String consignes = PromptAmeliorationsCv.reformulation(champ, demande.consigne());
		JsonNode reponse = demander(consignes,
				Map.of("langue", cv.getLangue(), "contenu", contenu, "proposition", demande));
		String apres = reponse.path("apres").stringValue(null);
		if (apres == null) {
			throw reponseIllisible();
		}
		if (ContenuCv.sansEspacesAuxBords(apres).isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
					"L'IA n'a pas proposé de reformulation exploitable. Réessayez.");
		}

		Set<String> nombres = nombresDuCv(contenu);
		if (demande.consigne() == Consigne.SANS_CHIFFRE) {
			boolean contientNombreACompleter = NOMBRE.matcher(apres).results().map(trouve -> trouve.group("valeur"))
					.anyMatch(valeur -> valeur == null || !nombres.contains(sansEspaces(valeur)));
			if (contientNombreACompleter) {
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
						"L'IA n'a pas pu proposer de version sans chiffre. Réessayez.");
			}
		} else {
			apres = remplacerNombresInconnus(apres, nombres);
		}
		return new Reformulation(apres, reponse.path("raison").stringValue(""));
	}

	private JsonNode demander(String consignes, Map<String, ?> donnees) {
		String demande = json.writeValueAsString(donnees).replace("<", "\\u003c");
		String reponse = assistant.generer(consignes, "<cv>\n" + demande + "\n</cv>");
		if (reponse == null) {
			throw reponseIllisible();
		}
		String texte = reponse.strip();
		if (texte.startsWith("```") && texte.endsWith("```") && texte.indexOf('\n') >= 0) {
			texte = texte.substring(texte.indexOf('\n') + 1, texte.length() - 3).strip();
		}
		try {
			JsonNode racine = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(texte);
			if (racine != null && racine.isObject()) {
				return racine;
			}
		} catch (JacksonException erreur) {
			throw reponseIllisible();
		}
		throw reponseIllisible();
	}

	private static String valeurActuelle(JsonNode contenu, String chemin) {
		JsonNode valeur = contenu.at("/" + chemin.replace('.', '/'));
		if (!valeur.isArray()) {
			return valeur.stringValue(null);
		}
		StringJoiner elements = new StringJoiner(", ");
		for (JsonNode element : valeur) {
			elements.add(element.stringValue(""));
		}
		return elements.toString();
	}

	private static Set<String> nombresDuCv(JsonNode contenu) {
		Set<String> nombres = new HashSet<>();
		indexerNombres(contenu, nombres);
		return nombres;
	}

	private static void indexerNombres(JsonNode noeud, Set<String> nombres) {
		if (noeud.isString()) {
			NOMBRE.matcher(noeud.stringValue()).results()
					.map(resultat -> resultat.group("valeur")).filter(Objects::nonNull)
					.map(AmeliorationsCv::sansEspaces).forEach(nombres::add);
		} else {
			noeud.forEach(enfant -> indexerNombres(enfant, nombres));
		}
	}

	private static String remplacerNombresInconnus(String texte, Set<String> nombres) {
		return NOMBRE.matcher(texte).replaceAll(trouve -> {
			String valeur = trouve.group("valeur");
			if (valeur != null && nombres.contains(sansEspaces(valeur))) {
				return Matcher.quoteReplacement(trouve.group());
			}
			return "[nombre]" + Objects.requireNonNullElse(trouve.group("unite"), "");
		});
	}

	private static String sansEspaces(String nombre) {
		return ESPACES_HORIZONTAUX.matcher(nombre).replaceAll("");
	}

	private static ResponseStatusException reponseIllisible() {
		return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
				"L'IA a renvoyé une réponse illisible. Réessayez.");
	}

	record Propositions(List<Proposition> propositions) {
	}

	record Proposition(String chemin, String avant, String apres, String raison) {
	}

	record Reformulation(String apres, String raison) {
	}

	record DemandeReformulation(@NotBlank(message = "Le chemin à reformuler est obligatoire.") String chemin,
			@NotNull(message = "Le texte actuel est obligatoire.") String avant,
			@NotBlank(message = "La proposition à reformuler est obligatoire.") String apres,
			@NotNull(message = "La consigne de reformulation est obligatoire.") Consigne consigne) {
	}

	enum Consigne {
		PLUS_COURT, AUTRE_VERSION, SANS_CHIFFRE;

		@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
		static Consigne depuisJson(String valeur) {
			return valueOf(valeur);
		}
	}
}
