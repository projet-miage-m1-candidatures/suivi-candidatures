package fr.miage.suivicandidatures.cv;

import java.text.Normalizer;
import java.time.Year;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import fr.miage.suivicandidatures.commun.AccordDeGenre;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import fr.miage.suivicandidatures.cv.PromptAmeliorationsCv.Champ;
import fr.miage.suivicandidatures.cv.PromptAmeliorationsCv.Section;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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
	private static final Predicate<JsonNode> PROPOSITION_LISIBLE = objet -> objet.path("chemin").isString() && objet.path("apres").isString();
	// Le poste visé reçoit l'intitulé de l'offre ; les autres champs, les preuves d'une exigence.
	private static final Set<Champ> CHAMPS_EXIGENCE = EnumSet.of(Champ.POSTE_VISE, Champ.RESUME, Champ.DESCRIPTION_EXPERIENCE,
			Champ.REALISATION, Champ.DESCRIPTION_PROJET);
	// Une expérience de domaine se renforce dans ses propres lignes : ni nouvelle ligne, ni résumé, ni projet.
	private static final Set<Champ> CHAMPS_EXPERIENCE = EnumSet.of(Champ.DESCRIPTION_EXPERIENCE, Champ.REALISATION);
	private static final Pattern LIGNE_EXPERIENCE = Pattern.compile("experiences\\.(\\d+)\\..+");
	private static final int MIN_CARACTERES_PREUVE = 3;
	// Chiffrer un résultat n'a de sens que pour une réalisation ou un projet, les unités que compte le score.
	private static final Set<Champ> CHAMPS_A_CHIFFRER = EnumSet.of(Champ.REALISATION, Champ.DESCRIPTION_PROJET);
	private static final Pattern A_COMPLETER = Pattern.compile("\\[à compléter[^\\]]*\\]", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	private static final int MAX_CONSEILS = 12;
	private static final int MAX_CARACTERES_CONSEIL = 300;
	private static final int MAX_CARACTERES_REPONSE = 500;
	private static final int MAX_CARACTERES_CONTEXTE = 600;
	private static final int MAX_MOTS_TITRE_PROJET = 8;
	private static final String CONSIGNES_PROPOSITIONS = PromptAmeliorationsCv.relecture();
	private static final Pattern NOMBRE = Pattern.compile(
			"(?:(?<valeur>(?:(?<![\\p{L}\\p{N}])[+−-])?\\p{Nd}++(?:\\h++\\p{Nd}{3}(?!\\p{Nd}))*+"
					+ "(?:[.,]\\p{Nd}++)*+)|\\[(?i:nombre|number)\\])(?<unite>\\h*%)?"); // « [number] » d'un CV en anglais devient [nombre]
	private static final Pattern NOUVELLE_REALISATION = Pattern.compile("experiences\\.(\\d+)\\.realisations\\.\\d+");
	private static final Pattern ESPACES_HORIZONTAUX = Pattern.compile("\\h");
	private static final Pattern MARQUEUR_NOMBRE = Pattern.compile("\\[nombre\\]");
	private static final Pattern MOT_TITRE = Pattern.compile("\\S+", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern MARQUEUR_SANS_UNITE = Pattern.compile(
			"\\[nombre\\](?!\\s*[\\p{L}%€$£])", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern CONSEIL_EN_DEBUT = Pattern.compile(
			"(?iu)^[\\s*\\\"«>]*(?:(?:conseils?|suggestions?|recommandations?|advice|tips?|recommendations?)\\s*[:：,]"
					+ "|(?:ajoutez|renseignez|précisez|indiquez|mentionnez|complétez|pensez à|consider adding"
					+ "|(?:please\\s+)?(?:add|include|specify))\\b)");
	/** Le CV ne parle jamais au candidat : « …, si vous l'avez fait » est un conseil glissé dans le texte proposé. */
	private static final Pattern ADRESSE_AU_CANDIDAT = Pattern.compile("(?iu)(?<!\\p{L})(?:si vous|if you)(?!\\p{L})");
	// Le terme placé pour le logiciel de tri sans rien dire de l'activité, malgré le prompt : nié (« …, sans déploiement de
	// réseaux informatiques ») ou accroché par une formule creuse (« dans le cadre de la publicité en ligne »).
	private static final Pattern NEGATION_AVANT_TERME = Pattern.compile(
			// Répétition bornée : non bornée, le moteur Java la déroule par récursion (pile saturée sur un long texte).
			"(?<!\\p{L})(?:sans|hors|without)(?:\\s+(?:aucune?|any|de|du|des|la|le|les|the)){0,3}\\s*(?:[dl]['’])?$");
	// Texte sans accents : « grace aux », « a l'aide des ».
	private static final Pattern FORMULE_CREUSE = Pattern.compile(
			"(?<!\\p{L})(?:dans le cadre (?:d['’]|(?:de|du|des)(?!\\p{L}))|a l['’]aide (?:d['’]|(?:de|du|des)(?!\\p{L}))"
					+ "|(?:en mobilisant|grace a|grace aux|grace au|as part of|through|to support)(?!\\p{L}))");
	// « Les tests unitaires ne figurent pas dans mon expérience » : la négation qui suit le terme (texte sans accents).
	private static final Pattern NEGATION = Pattern.compile(
			"(?<!\\p{L})(?:(?:ne|n['’])(?:\\s*\\p{L}+['’]?){0,3}?\\s+(?:pas|jamais|aucune?|plus|guere)|not|never|no longer|absent|absente|absents|absentes)(?!\\p{L})"
					+ "|n['’]t(?!\\p{L})");
	private static final Pattern CHAMPS_GERES_PAR_INTERFACE = Pattern.compile(
			"identite\\.(?:ville|codePostal|telephone|email|liens\\..+)|disponibilite\\..+|langues\\.\\d+\\.niveau|formations\\.\\d+\\.mention");
	private static final Pattern DATE_CV = Pattern.compile(DatesCv.ANNEE_MOIS);

	private final AssistantIa assistant;
	private final JsonMapper json;

	AmeliorationsCv(AssistantIa assistant, JsonMapper json) {
		this.assistant = assistant;
		this.json = json;
	}

	Propositions proposer(Cv cv, boolean enUnClic) {
		return proposer(cv, enUnClic, false);
	}

	/** chiffres : en un clic, garde les versions avec [nombre] (l'atelier les fait compléter une par une). */
	Propositions proposer(Cv cv, boolean enUnClic, boolean chiffres) {
		JsonNode contenu = json.valueToTree(cv.getContenu());
		String consignes = !enUnClic ? CONSIGNES_PROPOSITIONS
				: chiffres ? PromptAmeliorationsCv.EN_UN_CLIC_AVEC_CHIFFRES : PromptAmeliorationsCv.EN_UN_CLIC;
		Map<String, Object> donnees = Map.of("langue", cv.getLangue(), "contenu", contenu);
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
			String apres = verifierProposition(contenu, champ, chemin, avant,
					proposition.path("apres").stringValue(""), nombres);
			// En un clic sans chiffres, la version est appliquée telle quelle : un nombre inconnu (devenu [nombre]) l'écarte.
			if (apres == null || (enUnClic && !chiffres && MARQUEUR_NOMBRE.matcher(apres).find())) {
				continue;
			}
			cheminsRetenus.add(chemin);
			parSection.computeIfAbsent(champ.section(), section -> new ArrayList<>())
					.add(new Proposition(chemin, avant, apres, proposition.path("raison").stringValue(""), null));
		}
		List<Proposition> retenues = parSection.values().stream().flatMap(List::stream).toList();
		List<Conseil> conseils = enUnClic ? List.of() : filtrerConseils(reponse.path("conseils"), retenues, contenu);
		return new Propositions(retenues, conseils);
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
				&& erreurTextePropose(champ, corrige) == null && !perdUnNombre(champ, avant, corrige) ? corrige : null;
	}

	/**
	 * Une version qui perd un nombre du texte actuel l'appauvrit (« 85 magasins » devenu « un réseau national de
	 * magasins »). Sauf le résumé : sa règle de datation change « depuis 3 ans » en « depuis 2023 ».
	 */
	private static boolean perdUnNombre(Champ champ, String avant, String apres) {
		if (champ == Champ.RESUME) {
			return false;
		}
		Set<String> avantNombres = new HashSet<>();
		indexerNombres(avant, avantNombres);
		Set<String> apresNombres = new HashSet<>();
		indexerNombres(apres, apresNombres);
		return !apresNombres.containsAll(avantNombres);
	}

	Reformulation reformuler(Cv cv, DemandeReformulation demande) {
		Champ champ = Champ.pourChemin(demande.chemin());
		if (demande.consigne() == Consigne.AMELIORER && (champ == null || !champ.accepteAmelioration())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce champ ne peut pas être relu avec la consigne AMELIORER.");
		}
		if (demande.consigne() == Consigne.CHIFFRER && !CHAMPS_A_CHIFFRER.contains(champ)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seules une réalisation ou une description de projet se chiffrent.");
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
		if (demande.consigne() == Consigne.CHIFFRER) {
			// Le texte rendu tel quel veut dire « rien ne se compte ici » (tâche courante) : la page passe à la ligne suivante.
			String actuel = demande.avant().strip();
			return redigerAvecCorrection(consignes, donnees, nombres, null, texte -> texte.strip().equals(actuel) ? null
					: MARQUEUR_NOMBRE.matcher(texte).find() ? erreurTextePropose(champ, texte)
					: "« apres » doit contenir au moins un [nombre] suivi de son unité, ou recopier « proposition.avant » si rien ne se compte");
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

	/**
	 * Atelier CV : une proposition prête pour une exigence de l'offre. L'IA choisit la ligne à renforcer parmi
	 * {@code chemins}, reprend le terme exact de l'offre et rédige une phrase complète, que le candidat accepte s'il l'a
	 * vraiment fait, modifie ou refuse.
	 */
	Optional<Proposition> proposerPourExigence(Cv cv, DemandeExigence demande) {
		JsonNode contenu = json.valueToTree(cv.getContenu());
		// Une expérience de domaine ne s'invente pas : seule une ligne existante d'une expérience peut la nommer.
		boolean domaine = demande.pourExperienceDeDomaine();
		Set<Champ> autorises = domaine ? CHAMPS_EXPERIENCE : CHAMPS_EXIGENCE;
		Map<String, String> destinations = new LinkedHashMap<>();
		Set<Champ> champs = EnumSet.noneOf(Champ.class);
		for (String chemin : demande.chemins()) {
			Champ champ = Champ.pourChemin(chemin);
			String avant = champ != null && autorises.contains(champ) ? valeurPourIntegration(contenu, chemin, champ) : null;
			if (avant != null && !(domaine && avant.isBlank())) {
				destinations.put(chemin, avant);
				champs.add(champ);
			}
		}
		if (destinations.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Aucun passage du CV ne peut recevoir cette proposition.");
		}

		Map<String, Object> donnees = new HashMap<>(Map.of("langue", cv.getLangue(), "contenu", contenu,
				"exigence", Map.of("libelle", demande.libelle(), "termes", demande.termes(), "variantes", demande.variantesOuVide(),
						"conseil", Objects.requireNonNullElse(demande.conseil(), ""),
						"contexte", Objects.requireNonNullElse(demande.contexte(), "")),
				"aGarder", demande.aGarderOuVide(),
				"destinations", destinations.entrySet().stream()
						.map(destination -> Map.of("chemin", destination.getKey(), "texte", destination.getValue())).toList()));
		Set<String> nombres = nombresDuCv(contenu);
		String base = PromptAmeliorationsCv.exigence(champs) + (domaine ? PromptAmeliorationsCv.EXPERIENCE_DE_DOMAINE : "");
		String consignes = base;
		for (int essai = 1; essai <= 2; essai++) {
			JsonNode reponse = demander(consignes, donnees, PROPOSITION_LISIBLE);
			String chemin = reponse.path("chemin").stringValue();
			if (domaine && chemin.isBlank()) {
				return Optional.empty(); // aucune expérience n'en relève : le candidat corrige son parcours dans Mon CV
			}
			String avant = destinations.get(chemin);
			String apres = remplacerNombresInconnus(ContenuCv.sansEspacesAuxBords(reponse.path("apres").stringValue()), nombres);
			String preuve = domaine ? reponse.path("preuve").stringValue("").strip() : null;
			String erreur = avant == null ? "« chemin » (" + chemin + ") doit être exactement l'un de ces chemins : " + String.join(", ", destinations.keySet())
					: erreurPourExigence(Champ.pourChemin(chemin), avant, apres,
							Stream.concat(demande.termes().stream(), demande.variantesOuVide().stream()).toList());
			if (erreur == null) {
				erreur = erreurTermePerdu(avant, apres, demande.aGarderOuVide());
			}
			if (erreur == null && avant.isEmpty()) {
				erreur = erreurNouvelleLigne(contenu, chemin, apres);
			}
			if (erreur == null && domaine) {
				erreur = erreurPreuve(contenu, chemin, preuve);
			}
			if (erreur == null) {
				return Optional.of(new Proposition(chemin, avant, apres, reponse.path("raison").stringValue(""), preuve));
			}
			LOG.warn("Proposition pour une exigence (essai {}) refusée : {}", essai, erreur);
			consignes = base + PromptAmeliorationsCv.CORRECTION_TEXTE;
			donnees.put("reponsePrecedente", reponse);
			donnees.put("correction", "Ta réponse précédente ne respectait pas la règle : " + erreur + ". Corrige-la.");
		}
		throw echecCorrection(null);
	}

	private static String erreurPourExigence(Champ champ, String avant, String apres, List<String> termes) {
		if (apres.isEmpty() || apres.equals(avant)) {
			return "« apres » doit modifier le texte actuel";
		}
		String texte = sansAccents(A_COMPLETER.matcher(apres).replaceAll(" "));
		boolean termePresent = termes.stream().map(AmeliorationsCv::sansAccents).anyMatch(terme -> contientMot(texte, terme))
				|| champ == Champ.POSTE_VISE && termes.stream().anyMatch(terme -> AccordDeGenre.contient(texte, terme));
		if (!termePresent) {
			return "« apres » doit contenir mot pour mot l'un des termes de « exigence.termes » (ou, dans la langue du CV, de « exigence.variantes »)";
		}
		if (A_COMPLETER.matcher(apres).find()) {
			return "« apres » doit être un texte complet, sans passage [à compléter : …]";
		}
		if (champ == Champ.POSTE_VISE && AccordDeGenre.aUneMentionDeGenre(apres)) {
			return "« apres » n'a ni « (e) », « ·e », « H/F » ni « (m/f/d) » : l'intitulé est accordé au genre du titre actuel";
		}
		if (termes.stream().map(AmeliorationsCv::sansAccents).anyMatch(terme -> nie(texte, terme))
				|| NEGATION.matcher(texte).find() && !NEGATION.matcher(sansAccents(avant)).find()) {
			return "« apres » ne nie jamais le terme (« sans … », « without … ») : il décrit une activité qui l'emploie vraiment";
		}
		if (FORMULE_CREUSE.matcher(texte).find() && !FORMULE_CREUSE.matcher(sansAccents(avant)).find()) {
			return "« apres » n'accroche pas le terme par « dans le cadre de », « en mobilisant », « grâce à », « à l'aide de »,"
					+ " « as part of », « through » ou « to support » : le terme est le complément du verbe ou l'outil introduit par"
					+ " « avec », « sous » ou « with »";
		}
		return erreurTextePropose(champ, apres);
	}

	/** Un terme qui prouve une autre exigence de l'offre ne disparaît pas quand on réécrit la même ligne. */
	private static String erreurTermePerdu(String avant, String apres, List<String> aGarder) {
		String texteAvant = sansAccents(avant);
		String texteApres = sansAccents(apres);
		return aGarder.stream()
				.filter(terme -> contientMot(texteAvant, sansAccents(terme)) && !contientMot(texteApres, sansAccents(terme)))
				.findFirst()
				.map(terme -> "« apres » doit garder « " + terme + " » mot pour mot (« aGarder ») : ce terme de la ligne prouve"
						+ " une autre exigence. Ne le change pas en verbe : écris par exemple « … la " + terme + " … »")
				.orElse(null);
	}

	/** La preuve recopie un passage de l'expérience de la ligne réécrite, tel qu'il est dans le CV. */
	private static String erreurPreuve(JsonNode contenu, String chemin, String preuve) {
		Matcher ligne = LIGNE_EXPERIENCE.matcher(chemin);
		String cherche = comparable(preuve);
		if (ligne.matches() && cherche.length() >= MIN_CARACTERES_PREUVE) {
			JsonNode experience = contenu.path("experiences").path(Integer.parseInt(ligne.group(1)));
			List<String> passages = new ArrayList<>(Stream.of("poste", "entreprise", "description")
					.map(cle -> experience.path(cle).stringValue("")).toList());
			experience.path("realisations").forEach(realisation -> passages.add(realisation.stringValue("")));
			if (passages.stream().map(AmeliorationsCv::comparable).anyMatch(passage -> passage.contains(cherche))) {
				return null;
			}
		}
		return "« preuve » doit recopier mot pour mot un passage de la même expérience (poste, entreprise, description ou"
				+ " réalisation) qui relève du domaine ; si aucune expérience n'en relève, renvoie « chemin » vide";
	}

	private static String comparable(String texte) {
		return sansAccents(texte).replace('’', '\'').replaceAll("\\s+", " ").strip();
	}

	/** Le terme en mots entiers (« SAP » n'est pas dans « sapin »), au pluriel près (« fournisseurs »). */
	private static boolean contientMot(String texte, String terme) {
		return !terme.isBlank() && Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(terme) + "(?:s|x)?(?![\\p{L}\\p{N}])")
				.matcher(texte).find();
	}

	private static boolean nie(String texte, String terme) {
		for (int debut = terme.isBlank() ? -1 : texte.indexOf(terme); debut >= 0; debut = texte.indexOf(terme, debut + 1)) {
			if (NEGATION_AVANT_TERME.matcher(texte.substring(Math.max(0, debut - 30), debut)).find()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Une nouvelle réalisation ne décrit que son expérience : elle ne recopie pas une ligne existante et ne reprend pas
	 * le chiffre d'une autre expérience (les « 40 magasins » d'un stage dans un job étudiant).
	 */
	private static String erreurNouvelleLigne(JsonNode contenu, String chemin, String apres) {
		String texte = sansAccents(apres);
		// La ligne redite est citée : sans elle, l'IA proposait au second essai la même idée en d'autres mots.
		String redite = contenu.path("experiences").valueStream()
				.flatMap(experience -> Stream.concat(Stream.of(experience.path("description")), experience.path("realisations").valueStream()))
				.map(ligne -> ligne.stringValue("").strip())
				.filter(ligne -> {
					String comparee = sansAccents(sansPonctuationFinale(ligne));
					return comparee.length() >= 30 && texte.contains(comparee) || proches(mots(comparee), mots(texte));
				})
				.findFirst().orElse(null);
		if (redite != null) {
			return "une nouvelle ligne ne doit pas redire une ligne existante du CV (« " + redite + " ») : si cette ligne figure "
					+ "dans « destinations », réécris-la elle-même ; sinon, décris un autre fait";
		}
		Matcher experience = NOUVELLE_REALISATION.matcher(chemin);
		if (experience.matches()) {
			Set<String> siens = new HashSet<>();
			indexerNombres(contenu.path("experiences").path(Integer.parseInt(experience.group(1))), siens);
			Set<String> cites = new HashSet<>();
			indexerNombres(apres, cites);
			if (!siens.containsAll(cites)) {
				return "une nouvelle réalisation ne parle que de son expérience : n'y reprends aucun fait ni chiffre d'une autre expérience ou d'un projet";
			}
		}
		return null;
	}

	/** Les mots porteurs d'une ligne (4 lettres ou plus) : « de », « les », « avec » ne disent pas de quoi elle parle. */
	private static Set<String> mots(String texte) {
		Set<String> mots = new HashSet<>();
		for (String mot : texte.split("[^\\p{L}\\p{N}]+")) {
			if (mot.length() >= 4) {
				mots.add(mot);
			}
		}
		return mots;
	}

	/** Deux lignes disent la même chose quand elles partagent au moins 4 mots porteurs, la moitié de leurs mots réunis. */
	private static boolean proches(Set<String> a, Set<String> b) {
		Set<String> communs = new HashSet<>(a);
		communs.retainAll(b);
		Set<String> reunis = new HashSet<>(a);
		reunis.addAll(b);
		return communs.size() >= 4 && communs.size() * 2 >= reunis.size();
	}

	/** « Ligne. » → « Ligne » ; une boucle plutôt que « [.;!]+$ », dont le retour arrière rend le coût quadratique. */
	private static String sansPonctuationFinale(String ligne) {
		int fin = ligne.length();
		while (fin > 0 && ".;!".indexOf(ligne.charAt(fin - 1)) >= 0) {
			fin--;
		}
		return ligne.substring(0, fin);
	}

	private static String sansAccents(String texte) {
		return Normalizer.normalize(texte, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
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

	private static List<Conseil> filtrerConseils(JsonNode conseils, List<Proposition> propositions, JsonNode contenu) {
		if (!conseils.isArray()) {
			return List.of();
		}
		Set<String> textesProposes = new HashSet<>();
		Set<String> cheminsAvecNombre = new HashSet<>();
		for (Proposition proposition : propositions) {
			textesProposes.add(ContenuCv.sansEspacesAuxBords(proposition.apres()));
			textesProposes.add(ContenuCv.sansEspacesAuxBords(proposition.raison()));
			if (MARQUEUR_NOMBRE.matcher(proposition.apres()).find()) {
				cheminsAvecNombre.add(proposition.chemin());
			}
		}
		Set<Conseil> retenus = new LinkedHashSet<>();
		for (JsonNode conseil : conseils) {
			Section section = Section.depuis(conseil.path("section").stringValue(null));
			String message = ContenuCv.sansEspacesAuxBords(conseil.path("message").stringValue(null));
			// Compétences : le candidat les ajoute lui-même dans le formulaire de la relecture, sans question de l'IA.
			if (section == null || section == Section.COMPETENCES || message.isEmpty() || message.codePointCount(0, message.length()) > MAX_CARACTERES_CONSEIL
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
			if (retenus.size() == MAX_CONSEILS) {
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
		if (estConseilDeFormation(champ, texte) || ADRESSE_AU_CANDIDAT.matcher(texte).find()) {
			return "« apres » doit être un texte prêt à figurer dans le CV, sans conseil au candidat";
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
		if (donnees.get("langue") == LangueCv.EN) {
			consignes += PromptAmeliorationsCv.RAPPEL_ANGLAIS;
		}
		String demande = "<cv>\n" + json.writeValueAsString(donnees).replace("<", "\\u003c") + "\n</cv>";
		for (int essai = 1; essai <= 2; essai++) {
			String reponse = assistant.genererJsonRapide(consignes, demande);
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

	/** {@code preuve} : pour une expérience de domaine, le passage de l'expérience qui en relève déjà. */
	record Proposition(String chemin, String avant, String apres, String raison,
			@JsonInclude(JsonInclude.Include.NON_NULL) String preuve) {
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

	record DemandeExigence(
			@NotBlank(message = "L'exigence est obligatoire.") @Size(max = 200, message = "L'exigence doit contenir au plus 200 caractères.") String libelle,
			@NotEmpty(message = "Au moins un terme de l'offre est obligatoire.") @Size(max = 8, message = "Au plus 8 termes de l'offre.")
			List<@NotBlank(message = "Un terme de l'offre est vide.") @Size(max = 100, message = "Un terme de l'offre doit contenir au plus 100 caractères.") String> termes,
			@Size(max = MAX_CARACTERES_CONSEIL, message = "Le conseil doit contenir au plus 300 caractères.") String conseil,
			@Size(max = MAX_CARACTERES_CONTEXTE, message = "L'extrait de l'offre doit contenir au plus 600 caractères.") String contexte,
			@NotEmpty(message = "Au moins un endroit du CV est obligatoire.") @Size(max = 40, message = "Au plus 40 endroits du CV.")
			List<@NotBlank(message = "Un chemin est vide.") @Size(max = 60, message = "Un chemin doit contenir au plus 60 caractères.") String> chemins,
			/* Les équivalents de la grille, dont la traduction : un CV en anglais n'emploie pas le terme français. */
			@Size(max = 8, message = "Au plus 8 variantes.")
			List<@NotBlank(message = "Une variante est vide.") @Size(max = 100, message = "Une variante doit contenir au plus 100 caractères.") String> variantes,
			/* Une expérience d'un domaine (« expérience en administratif ») : l'IA ne renforce qu'une ligne d'une
			   expérience qui en relève déjà, et cite le passage qui le montre. */
			Boolean experienceDeDomaine,
			/* Les termes ajoutés pendant la séance ou qui prouvent déjà une autre exigence : la ligne réécrite qui en
			   contient un doit le garder. */
			@Size(max = 40, message = "Au plus 40 termes à garder.")
			List<@NotBlank(message = "Un terme à garder est vide.") @Size(max = 100, message = "Un terme à garder doit contenir au plus 100 caractères.") String> aGarder) {

		List<String> variantesOuVide() {
			return variantes == null ? List.of() : variantes;
		}

		List<String> aGarderOuVide() {
			return aGarder == null ? List.of() : aGarder;
		}

		boolean pourExperienceDeDomaine() {
			return Boolean.TRUE.equals(experienceDeDomaine);
		}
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
		PLUS_COURT, AUTRE_VERSION, SANS_CHIFFRE, AMELIORER, CHIFFRER;

		@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
		static Consigne depuisJson(String valeur) {
			return valueOf(valeur);
		}
	}
}
