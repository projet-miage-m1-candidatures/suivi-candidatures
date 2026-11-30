package fr.miage.suivicandidatures.cv;

import java.time.Year;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import fr.miage.suivicandidatures.cv.PromptAmeliorationsCv.Champ;
import fr.miage.suivicandidatures.cv.PromptAmeliorationsCv.Section;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
class AmeliorationsCv {

	private static final Logger LOG = LoggerFactory.getLogger(AmeliorationsCv.class);
	private static final Predicate<JsonNode> REFORMULATION_LISIBLE = objet -> objet.path("apres").isString();
	private static final int MAX_PROPOSITIONS = 25;
	private static final int MAX_CONSEILS = 12;
	private static final int MAX_CARACTERES_CONSEIL = 300;
	private static final int MAX_CARACTERES_REPONSE = 500;
	private static final int MAX_MOTS_TITRE_PROJET = 8;
	private static final String CONSIGNES_PROPOSITIONS = PromptAmeliorationsCv.relecture();
	private static final String CONSIGNES_ADAPTATION = PromptAmeliorationsCv.relecture(true)
			+ PromptAmeliorationsCv.ADAPTATION_OFFRE;
	private static final Pattern NOMBRE = Pattern.compile(
			"(?:(?<valeur>(?:(?<![\\p{L}\\p{N}])[+−-])?\\p{Nd}++(?:\\h++\\p{Nd}{3}(?!\\p{Nd}))*+"
					+ "(?:[.,]\\p{Nd}++)*+)|\\[nombre\\])(?<unite>\\h*%)?");
	private static final Pattern ESPACES_HORIZONTAUX = Pattern.compile("\\h");
	private static final Pattern MARQUEUR_NOMBRE = Pattern.compile("\\[nombre\\]");
	private static final Pattern MOT_TITRE = Pattern.compile("\\S+", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern MARQUEUR_SANS_UNITE = Pattern.compile(
			"\\[nombre\\](?!\\s*[\\p{L}%€$£])", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern CONSEIL_EN_DEBUT = Pattern.compile(
			"(?iu)^[\\s*\\\"«>]*(?:(?:conseils?|suggestions?|recommandations?|advice|tips?|recommendations?)\\s*[:：,]"
					+ "|(?:ajoutez|renseignez|précisez|indiquez|mentionnez|complétez|pensez à|consider adding"
					+ "|(?:please\\s+)?(?:add|include|specify))\\b)");
	private static final Pattern CHAMPS_GERES_PAR_INTERFACE = Pattern.compile(
			"identite\\.(?:ville|telephone|email|liens\\..+)|disponibilite\\..+|langues\\.\\d+\\.niveau|formations\\.\\d+\\.mention");
	private static final Pattern DATE_CV = Pattern.compile(DatesCv.ANNEE_MOIS);

	private final AssistantIa assistant;
	private final JsonMapper json;
	private final OffrePourAdaptation offres;

	AmeliorationsCv(AssistantIa assistant, JsonMapper json, OffrePourAdaptation offres) {
		this.assistant = assistant;
		this.json = json;
		this.offres = offres;
	}

	Propositions proposer(Long candidatId, Cv cv, boolean enUnClic, Long analyse) {
		JsonNode contenu = json.valueToTree(cv.getContenu());
		boolean avecOffre = analyse != null;
		String consignes = avecOffre ? CONSIGNES_ADAPTATION : CONSIGNES_PROPOSITIONS;
		Map<String, Object> donnees = Map.of("langue", cv.getLangue(), "contenu", contenu);
		Predicate<String> ajouteUnTermeAbsent = texte -> false;
		if (avecOffre) {
			var adaptation = offres.lire(candidatId, analyse, contenu);
			donnees = Map.of("langue", cv.getLangue(), "contenu", contenu, "offre", adaptation.offre());
			ajouteUnTermeAbsent = adaptation.ajouteUnTermeAbsent();
		}
		if (enUnClic) {
			consignes += PromptAmeliorationsCv.VARIANTE_EN_UN_CLIC;
		}
		JsonNode reponse = demander(consignes, donnees, objet -> objet.path("propositions").isArray());
		JsonNode propositions = reponse.path("propositions");

		Set<String> nombres = nombresDuCv(contenu);
		Map<Section, List<Proposition>> parSection = new EnumMap<>(Section.class);
		Set<String> cheminsRetenus = new HashSet<>();
		for (JsonNode proposition : propositions) {
			String chemin = proposition.path("chemin").stringValue(null);
			Champ champ = Champ.pourChemin(chemin);
			if (champ == null || cheminsRetenus.contains(chemin)) {
				continue;
			}
			String avant = proposition.path("avant").stringValue(null);
			String textePropose = proposition.path("apres").stringValue("");
			String apres = verifierProposition(contenu, champ, chemin, avant, textePropose, nombres);
			if (apres == null || ajouteUnTermeAbsent.test(textePropose)
					|| (!apres.equals(textePropose) && ajouteUnTermeAbsent.test(apres))) {
				continue;
			}
			String variante = enUnClic && MARQUEUR_NOMBRE.matcher(apres).find()
					? proposition.path("apresSansChiffre").stringValue("") : "";
			String apresSansChiffre = ContenuCv.sansEspacesAuxBords(variante).isEmpty() || variante.equals(avant)
					|| contientNombreACompleter(variante, nombres) || ajouteUnTermeAbsent.test(variante) ? null : variante;
			cheminsRetenus.add(chemin);
			parSection.computeIfAbsent(champ.section(), section -> new ArrayList<>())
					.add(new Proposition(chemin, avant, apres, proposition.path("raison").stringValue(""), apresSansChiffre));
		}
		List<Proposition> retenues = parSection.values().stream().flatMap(List::stream).limit(MAX_PROPOSITIONS).toList();
		return new Propositions(retenues, filtrerConseils(reponse.path("conseils"), retenues, contenu, avecOffre));
	}

	static String verifierProposition(JsonNode contenu, String chemin, String avant, String apres) {
		Champ champ = Champ.pourChemin(chemin);
		return champ == null || apres == null ? null
				: verifierProposition(contenu, champ, chemin, avant, apres, nombresDuCv(contenu));
	}

	private static String verifierProposition(JsonNode contenu, Champ champ, String chemin, String avant,
			String apres, Set<String> nombres) {
		String actuel = valeurActuelle(contenu, chemin, champ);
		if (actuel == null || !actuel.equals(avant)) {
			return null;
		}
		String corrige = remplacerNombresInconnus(apres, nombres);
		return !ContenuCv.sansEspacesAuxBords(corrige).isEmpty() && !corrige.equals(avant)
				&& erreurTextePropose(champ, corrige) == null ? corrige : null;
	}

	Reformulation reformuler(Cv cv, DemandeReformulation demande) {
		Champ champ = Champ.pourChemin(demande.chemin());
		if (demande.consigne() == Consigne.AMELIORER && (champ == null || !champ.accepteAmelioration())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce champ ne peut pas être relu avec la consigne AMELIORER.");
		}
		JsonNode contenu = json.valueToTree(cv.getContenu());
		String avant = champ == null ? null : valeurActuelle(contenu, demande.chemin(), champ);
		if (avant == null && champ == Champ.REALISATION && estNouvelleRealisation(contenu, demande.chemin())) {
			avant = "";
		}
		verifierTexteActuel(avant, demande.avant());

		String consignes = PromptAmeliorationsCv.reformulation(champ, demande.consigne());
		if (demande.reponse() != null) {
			consignes += PromptAmeliorationsCv.FAITS_CONFIRMES;
		}
		if (champ == Champ.TITRE_PROJET && demande.consigne() == Consigne.AMELIORER) {
			String cheminDescription = demande.chemin().substring(0, demande.chemin().lastIndexOf('.') + 1) + "description";
			String description = Objects.requireNonNullElse(valeurActuelle(contenu, cheminDescription), "");
			Set<String> nombres = new HashSet<>();
			indexerNombres(demande.avant(), nombres);
			return redigerAvecCorrection(consignes, Map.of("descriptionProjet", description, "proposition", demande), nombres, null,
					texte -> erreurTitreProjet(demande.avant(), texte));
		}
		Map<String, ?> donnees = Map.of("langue", cv.getLangue(), "contenu", contenu, "proposition", demande);
		Set<String> nombres = nombresDuCv(contenu);
		if (demande.reponse() != null) {
			indexerNombres(demande.reponse(), nombres);
		}
		if (demande.consigne() != Consigne.SANS_CHIFFRE) {
			return redigerAvecCorrection(consignes, donnees, nombres, null, texte -> erreurTextePropose(champ, texte));
		}

		JsonNode reponse = demander(consignes, donnees, REFORMULATION_LISIBLE);
		String apres = reponse.path("apres").stringValue();
		if (contientNombreACompleter(apres, nombres)) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
					"L'IA n'a pas pu proposer de version sans chiffre. Réessayez.");
		}
		if (estConseilDeFormation(champ, apres)) {
			throw echecCorrection(null);
		}
		return reformulationNonVide(apres, reponse);
	}

	private static boolean contientNombreACompleter(String texte, Set<String> nombres) {
		return NOMBRE.matcher(texte).results().map(trouve -> trouve.group("valeur"))
				.anyMatch(valeur -> valeur == null || !nombres.contains(sansEspaces(valeur)));
	}

	Reformulation integrer(Cv cv, DemandeIntegration demande) {
		JsonNode contenu = json.valueToTree(cv.getContenu());
		Champ champ = Champ.pourChemin(demande.chemin());
		String avant = valeurPourIntegration(contenu, demande.chemin(), champ);
		verifierTexteActuel(avant, demande.avant());

		Map<String, ?> donnees = Map.of(
				"langue", cv.getLangue(), "contenu", contenu, "chemin", demande.chemin(), "avant", avant,
				"question", Objects.requireNonNullElse(demande.question(), ""), "reponse", demande.reponse());
		Set<String> nombres = nombresDuCv(contenu);
		indexerNombres(demande.reponse(), nombres);
		return redigerAvecCorrection(PromptAmeliorationsCv.integration(champ), donnees, nombres, avant,
				texte -> erreurTextePropose(champ, texte));
	}

	private Reformulation redigerAvecCorrection(String consignes, Map<String, ?> donnees, Set<String> nombres,
			String avantIntegration, Function<String, String> erreurTexte) {
		JsonNode reponse = demander(consignes, donnees, REFORMULATION_LISIBLE);
		String textePropose = reponse.path("apres").stringValue();
		if (textePropose.equals(avantIntegration)) {
			return reformulation(textePropose, reponse);
		}
		String apres = remplacerNombresInconnus(textePropose, nombres);
		String erreur = erreurTexte.apply(apres);
		if (erreur == null) {
			return reformulationNonVide(apres, reponse);
		}

		Map<String, Object> donneesCorrection = new HashMap<>(donnees);
		donneesCorrection.put("reponsePrecedente", apres);
		donneesCorrection.put("correction", "Ta réponse précédente ne respectait pas la règle : " + erreur + ". Corrige-la.");
		try {
			JsonNode correction = demander(consignes + PromptAmeliorationsCv.CORRECTION_TEXTE, donneesCorrection,
					REFORMULATION_LISIBLE);
			String correctionProposee = correction.path("apres").stringValue();
			if (correctionProposee.equals(avantIntegration)) {
				return reformulation(correctionProposee, correction);
			}
			String texteCorrige = remplacerNombresInconnus(correctionProposee, nombres);
			if (erreurTexte.apply(texteCorrige) == null) {
				return reformulationNonVide(texteCorrige, correction);
			}
		} catch (ResponseStatusException echec) {
			throw echecCorrection(echec);
		}
		throw echecCorrection(null);
	}

	private static ResponseStatusException echecCorrection(Throwable cause) {
		return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
				"L'IA n'a pas réussi à rédiger ce texte. Réessayez ou précisez votre réponse.", cause);
	}

	private static void verifierTexteActuel(String actuel, String avant) {
		if (actuel == null || !actuel.equals(avant)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Le champ à reformuler est introuvable ou son texte a changé.");
		}
	}

	private static Reformulation reformulationNonVide(String apres, JsonNode reponse) {
		if (ContenuCv.sansEspacesAuxBords(apres).isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
					"L'IA n'a pas proposé de reformulation exploitable. Réessayez.");
		}
		return reformulation(apres, reponse);
	}

	private static Reformulation reformulation(String apres, JsonNode reponse) {
		return new Reformulation(apres, reponse.path("raison").stringValue(""));
	}

	private static List<Conseil> filtrerConseils(JsonNode conseils, List<Proposition> propositions, JsonNode contenu,
			boolean avecOffre) {
		if (!conseils.isArray()) {
			return List.of();
		}
		Set<String> textesProposes = new HashSet<>();
		Set<String> cheminsAvecNombre = new HashSet<>();
		for (Proposition proposition : propositions) {
			textesProposes.add(ContenuCv.sansEspacesAuxBords(proposition.apres()));
			textesProposes.add(ContenuCv.sansEspacesAuxBords(proposition.raison()));
			if (!avecOffre && MARQUEUR_NOMBRE.matcher(proposition.apres()).find()) {
				cheminsAvecNombre.add(proposition.chemin());
			}
		}
		Set<Conseil> retenus = new LinkedHashSet<>();
		for (JsonNode conseil : conseils) {
			Section section = Section.depuis(conseil.path("section").stringValue(null));
			String message = ContenuCv.sansEspacesAuxBords(conseil.path("message").stringValue(null));
			if (section == null || message.isEmpty() || message.codePointCount(0, message.length()) > MAX_CARACTERES_CONSEIL
					|| textesProposes.contains(message)) {
				continue;
			}
			String chemin = conseil.path("chemin").stringValue(null);
			if (chemin != null && (cheminsAvecNombre.contains(chemin) || CHAMPS_GERES_PAR_INTERFACE.matcher(chemin).matches())) {
				continue;
			}
			Champ champ = Champ.pourChemin(chemin);
			String cible = cheminConseilValide(contenu, chemin, champ);
			if (champ == Champ.REALISATION && cible == null) {
				continue;
			}
			retenus.add(new Conseil(section, message, cible));
			if (!avecOffre && retenus.size() == MAX_CONSEILS) {
				break;
			}
		}
		return List.copyOf(retenus);
	}

	private static String cheminConseilValide(JsonNode contenu, String chemin, Champ champ) {
		return valeurPourIntegration(contenu, chemin, champ) == null ? null : chemin;
	}

	private static String valeurPourIntegration(JsonNode contenu, String chemin, Champ champ) {
		if (champ == null) {
			return null;
		}
		if (champ == Champ.REALISATION && estNouvelleRealisation(contenu, chemin)) {
			return "";
		}
		return valeurActuelle(contenu, chemin);
	}

	private static boolean estNouvelleRealisation(JsonNode contenu, String chemin) {
		int separateur = chemin.lastIndexOf('.');
		JsonNode realisations = contenu.at("/" + chemin.substring(0, separateur).replace('.', '/'));
		return realisations.isArray() && chemin.substring(separateur + 1).equals(Integer.toString(realisations.size()));
	}

	private static boolean estConseilDeFormation(Champ champ, String texte) {
		return champ == Champ.DESCRIPTION_FORMATION && CONSEIL_EN_DEBUT.matcher(texte).find();
	}

	private static String erreurTitreProjet(String avant, String texte) {
		if (texte.equals(avant)) {
			return null;
		}
		if (NOMBRE.matcher(texte).find()) {
			return "le titre de projet ne doit contenir ni nombre ni [nombre]";
		}
		return MOT_TITRE.matcher(texte).results().limit(MAX_MOTS_TITRE_PROJET + 1).count() > MAX_MOTS_TITRE_PROJET
				? "le titre de projet doit comporter au plus " + MAX_MOTS_TITRE_PROJET + " mots" : null;
	}

	private static String erreurTextePropose(Champ champ, String texte) {
		if (estConseilDeFormation(champ, texte)) {
			return "« apres » doit être une description prête à figurer dans le CV, sans conseil au candidat";
		}
		int maximum = switch (champ) {
			case REALISATION -> 2;
			case DESCRIPTION_PROJET -> 1;
			default -> 0;
		};
		boolean sansUnite = MARQUEUR_SANS_UNITE.matcher(texte).find();
		if (MARQUEUR_NOMBRE.matcher(texte).results().limit(maximum + 1).count() > maximum) {
			String limite = switch (maximum) {
				case 0 -> "aucun [nombre] dans ce champ";
				case 1 -> "un seul [nombre] au maximum dans ce champ";
				default -> "deux [nombre] au maximum dans ce champ";
			};
			return sansUnite && maximum > 0 ? limite + " et chaque [nombre] doit être suivi de son unité" : limite;
		}
		return sansUnite ? "chaque [nombre] doit être suivi de son unité" : null;
	}

	private JsonNode demander(String consignes, Map<String, ?> donnees, Predicate<JsonNode> formatAttendu) {
		String demande = "<cv>\n" + json.writeValueAsString(donnees).replace("<", "\\u003c") + "\n</cv>";
		for (int essai = 1; essai <= 2; essai++) {
			String reponse = assistant.genererJson(consignes, demande);
			int longueur = reponse == null ? 0 : reponse.length();
			String texte = reponse == null ? "" : reponse.strip();
			if (texte.startsWith("```") && texte.endsWith("```") && texte.indexOf('\n') >= 0) {
				texte = texte.substring(texte.indexOf('\n') + 1, texte.length() - 3).strip();
			}
			try {
				JsonNode racine = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(texte);
				if (racine != null && racine.isObject() && formatAttendu.test(racine)) {
					return racine;
				}
				LOG.warn("Améliorations CV (essai {}) : format JSON inattendu, longueur={} caractères", essai, longueur);
			} catch (JacksonException erreur) {
				var position = erreur.getLocation();
				LOG.warn("Améliorations CV (essai {}) : JSON illisible, longueur={} caractères, ligne={}, colonne={}",
						essai, longueur, position == null ? -1 : position.getLineNr(),
						position == null ? -1 : position.getColumnNr());
			}
		}
		throw reponseIllisible();
	}

	private static String valeurActuelle(JsonNode contenu, String chemin, Champ champ) {
		String texte = valeurActuelle(contenu, chemin);
		return champ.accepteLeVide() || !ContenuCv.sansEspacesAuxBords(texte).isEmpty() ? texte : null;
	}

	private static String valeurActuelle(JsonNode contenu, String chemin) {
		String pointeur = "/" + chemin.replace('.', '/');
		JsonNode valeur = contenu.at(pointeur);
		if (valeur.isArray()) {
			StringJoiner elements = new StringJoiner(", ");
			for (JsonNode element : valeur) {
				elements.add(element.stringValue(""));
			}
			return elements.toString();
		}
		if ((valeur.isNull() || valeur.isMissingNode()) && contenu.at(pointeur.substring(0, pointeur.lastIndexOf('/'))).isObject()) {
			return "";
		}
		return valeur.stringValue(null);
	}

	private static Set<String> nombresDuCv(JsonNode contenu) {
		Set<String> nombres = new HashSet<>();
		indexerNombres(contenu, nombres);
		Set<Integer> annees = new HashSet<>();
		int anneeCourante = Year.now().getValue();
		for (String section : List.of("experiences", "formations")) {
			for (JsonNode periode : contenu.path(section)) {
				ajouterAnnee(periode.path("debut"), annees);
				ajouterAnnee(periode.path("fin"), annees);
				if (periode.path("enCours").asBoolean()) {
					annees.add(anneeCourante);
				}
			}
		}
		for (JsonNode certification : contenu.path("certifications")) {
			ajouterAnnee(certification.path("date"), annees);
		}
		for (int debut : annees) {
			for (int fin : annees) {
				if (fin > debut) {
					nombres.add(Integer.toString(fin - debut));
				}
			}
		}
		return nombres;
	}

	private static void ajouterAnnee(JsonNode date, Set<Integer> annees) {
		String texte = date.stringValue("");
		if (!texte.isEmpty() && DATE_CV.matcher(texte).matches()) {
			annees.add(Integer.parseInt(texte.substring(0, 4)));
		}
	}

	private static void indexerNombres(JsonNode noeud, Set<String> nombres) {
		if (noeud.isString()) {
			indexerNombres(noeud.stringValue(), nombres);
		} else {
			noeud.forEach(enfant -> indexerNombres(enfant, nombres));
		}
	}

	private static void indexerNombres(String texte, Set<String> nombres) {
		NOMBRE.matcher(texte).results().map(resultat -> resultat.group("valeur")).filter(Objects::nonNull)
				.map(AmeliorationsCv::sansEspaces).forEach(nombres::add);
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

	record Propositions(List<Proposition> propositions, List<Conseil> conseils) {
	}

	record Proposition(String chemin, String avant, String apres, String raison,
			@JsonInclude(JsonInclude.Include.NON_NULL) String apresSansChiffre) {
	}

	record Conseil(Section section, String message, String chemin) {
	}

	record Reformulation(String apres, String raison) {
	}

	record DemandeIntegration(String chemin, String avant,
			@Size(max = MAX_CARACTERES_CONSEIL, message = "La question doit contenir au plus 300 caractères.") String question,
			@NotBlank(message = "La réponse du candidat est obligatoire.")
			@Size(max = MAX_CARACTERES_REPONSE, message = "La réponse du candidat doit contenir au plus 500 caractères.") String reponse) {
	}

	record DemandeReformulation(@NotBlank(message = "Le chemin à reformuler est obligatoire.") String chemin,
			@NotNull(message = "Le texte actuel est obligatoire.") String avant,
			@NotBlank(message = "La proposition à reformuler est obligatoire.") String apres,
			@NotNull(message = "La consigne de reformulation est obligatoire.") Consigne consigne,
			@JsonInclude(JsonInclude.Include.NON_NULL)
			@Size(max = MAX_CARACTERES_CONSEIL, message = "La question doit contenir au plus 300 caractères.") String question,
			@JsonInclude(JsonInclude.Include.NON_NULL)
			@Size(max = MAX_CARACTERES_REPONSE, message = "La réponse du candidat doit contenir au plus 500 caractères.") String reponse) {
	}

	enum Consigne {
		PLUS_COURT, AUTRE_VERSION, SANS_CHIFFRE, AMELIORER;

		@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
		static Consigne depuisJson(String valeur) {
			return valueOf(valeur);
		}
	}
}
