package fr.miage.suivicandidatures.analyses;

import static fr.miage.suivicandidatures.analyses.VerificationAnalyse.reponseIllisible;
import static fr.miage.suivicandidatures.analyses.VerificationAnalyse.texte;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

final class GrilleOffre {

	private static final Logger LOG = LoggerFactory.getLogger(GrilleOffre.class);
	private static final int MAX_TERMES_OFFRE = 4;
	private static final int MAX_VARIANTES = 6;
	/** Mots de catégorie : ils ne prouvent pas un outil précis nommé par l'offre (« ETL » pour « BigL »). */
	private static final Set<String> CATEGORIES_OUTIL = Stream.of("ETL", "ELT", "cloud", "BI", "data",
			"big data", "base de données", "bases de données", "database", "databases", "SGBD", "BDD", "outil", "outils",
			"logiciel", "logiciels", "framework", "frameworks", "langage", "langages", "plateforme", "tools", "software",
			"data integration", "intégration de données", "DevOps", "CI/CD", "conteneurs", "containers")
			.map(RechercheTerme::normaliser).collect(Collectors.toUnmodifiableSet());
	/** Mots que presque tout CV contient : seuls, ils prouveraient n'importe quelle exigence (« entreprise », « clients »). */
	private static final Set<String> TERMES_GENERIQUES = Stream.of("entreprise", "entreprises", "société", "client",
			"clients", "service", "services", "équipe", "équipes", "poste", "mission", "missions", "travail", "activité",
			"activités", "projet", "projets", "gérer", "assurer", "participer", "réaliser", "travailler", "company",
			"customer", "customers", "team", "work", "job", "manage")
			.map(RechercheTerme::normaliser).collect(Collectors.toUnmodifiableSet());
	private static final String BORD_MOT = "[\\p{L}\\p{N}]";
	/** Une durée (« 5 An(s) », « 3 years of experience ») ne prouve rien : seules les dates des expériences la mesurent. */
	private static final Pattern DUREE = Pattern.compile("(?iu)^\\d+\\s*(?:an\\(s\\)|ans?|années?|years?|mois|months?)(?!\\p{L})");

	static final List<Integer> NIVEAUX_ETUDES = List.of(-1, 0, 2, 3, 5, 8);
	static final List<String> NIVEAUX_LANGUE = List.of("A1", "A2", "B1", "B2", "C1", "C2");
	static final Set<String> PERMIS = Set.of("AM", "A1", "A2", "A", "B", "BE", "C1", "C1E", "C", "CE", "D1", "D1E", "D", "DE");

	private GrilleOffre() {}

	static List<Exigence> verifier(JsonNode reponse, String offre) {
		JsonNode brutes = reponse.path("exigences");
		List<Exigence> exigences = new ArrayList<>();
		if (brutes.isArray()) {
			for (int i = 0; i < brutes.size(); i++) {
				int index = i + 1;
				if (index > 15) {
					ignorer(index, "limite de 15 exigences");
					continue;
				}
				Exigence exigence = lire(brutes.path(i), offre, index);
				if (exigence != null) {
					ajouterExigence(exigences, exigence, index);
				}
			}
		}
		// Une offre courte peut n'avoir qu'une ou deux exigences : seule une grille vide est illisible.
		if (exigences.isEmpty()) {
			LOG.warn("Grille : aucune exigence valide à l’extraction");
			throw reponseIllisible();
		}
		return List.copyOf(exigences);
	}

	private static Exigence lire(JsonNode brute, String offre, int index) {
		String libelle = texte(brute, "libelle");
		if (RechercheTerme.normaliser(libelle).isEmpty()) {
			ignorer(index, "libellé vide");
			return null;
		}
		Categorie categorie = enumValide(Categorie.class, brute, "categorie");
		if (categorie == null || categorie == Categorie.METHODE || categorie == Categorie.AUTRE) {
			ignorer(index, "catégorie inconnue ou historique");
			return null;
		}
		Importance importance = enumValide(Importance.class, brute, "importance");
		if (importance == null) {
			ignorer(index, "importance inconnue");
			return null;
		}
		if (libelle.codePointCount(0, libelle.length()) > 120) {
			libelle = libelle.substring(0, libelle.offsetByCodePoints(0, 120)).strip();
			corriger(index, "libellé tronqué à 120 caractères");
		}

		boolean formation = categorie == Categorie.FORMATION;
		Integer annees = entier(brute, "anneesMin", index, n -> categorie == Categorie.EXPERIENCE && n > 0);
		String permis = option(brute, "permis", index, code -> formation && PERMIS.contains(code));
		Integer etudes = entier(brute, "niveauEtudesMin", index, n -> formation && permis == null && NIVEAUX_ETUDES.contains(n));
		String niveau = option(brute, "niveauMin", index, code -> categorie == Categorie.LANGUE && NIVEAUX_LANGUE.contains(code));
		List<String> domaines = new ArrayList<>();
		if (formation) {
			Set<String> dejaVus = new HashSet<>();
			lireTermes(brute, "domaines", index, terme -> ajouter(terme, domaines, dejaVus, 4, "domaines", index));
		} else {
			JsonNode valeur = brute.path("domaines");
			if (!valeur.isMissingNode() && !valeur.isNull() && !(valeur.isArray() && valeur.isEmpty())) {
				corriger(index, "domaines hors de la catégorie FORMATION");
			}
		}

		Set<String> dejaVus = new HashSet<>();
		List<String> exacts = new ArrayList<>();
		List<String> variantes = new ArrayList<>();
		lireTermes(brute, "termesOffre", index, terme -> {
			boolean court = termeCourt(terme);
			if (court && new RechercheTerme(terme).trouve(offre)) {
				ajouter(terme, exacts, dejaVus, MAX_TERMES_OFFRE, "termesOffre", index);
			} else if (ajouter(terme, variantes, dejaVus, MAX_VARIANTES, "variantes", index)) {
				corriger(index, court ? "terme absent de l’offre déplacé dans variantes"
						: "terme trop long déplacé dans variantes");
			}
		});
		lireTermes(brute, "variantes", index, terme -> {
			if (exacts.size() < MAX_TERMES_OFFRE && termeCourt(terme) && new RechercheTerme(terme).trouve(offre)) {
				if (ajouter(terme, exacts, dejaVus, MAX_TERMES_OFFRE, "termesOffre", index)) {
					corriger(index, "variante présente dans l’offre déplacée dans termesOffre");
				}
			} else {
				ajouter(terme, variantes, dejaVus, MAX_VARIANTES, "variantes", index);
			}
		});
		if (categorie == Categorie.EXPERIENCE) {
			boolean exactsRetires = exacts.removeIf(GrilleOffre::duree);
			boolean variantesRetirees = variantes.removeIf(GrilleOffre::duree);
			if (exactsRetires || variantesRetirees) {
				corriger(index, "durée retirée des termes : seules les dates des expériences la mesurent");
			}
		}
		retirerFragments(exacts, offre, index);
		if (exacts.isEmpty() && annees == null
				&& variantes.stream().noneMatch(t -> !termeCourt(t) && new RechercheTerme(t).trouve(offre))) {
			ignorer(index, "aucun terme exact dans l’offre");
			return null;
		}
		if (categorie == Categorie.OUTIL && exacts.stream().anyMatch(t -> !categorieOutil(t))) {
			boolean exactsRetires = exacts.removeIf(GrilleOffre::categorieOutil);
			boolean variantesRetirees = variantes.removeIf(GrilleOffre::categorieOutil);
			if (exactsRetires || variantesRetirees) {
				corriger(index, "mot de catégorie retiré : l’offre nomme des outils précis");
			}
		}
		return new Exigence(libelle, categorie, importance, List.copyOf(exacts), List.copyOf(variantes),
				annees, niveau, etudes, List.copyOf(domaines), permis);
	}

	/**
	 * Retire un terme que l'offre n'écrit qu'à l'intérieur d'un autre terme de l'exigence : « Compose » pour
	 * « Docker Compose » prouverait aussi « Jetpack Compose ». « Docker », écrit seul ailleurs dans l'offre, reste.
	 */
	private static void retirerFragments(List<String> exacts, String offre, int index) {
		List<String> fragments = exacts.stream().filter(terme -> terme.codePointCount(0, terme.length()) > 2)
				.filter(terme -> {
					List<String> englobants = exacts.stream().filter(autre -> !autre.equals(terme)
							&& contient(RechercheTerme.normaliser(autre), RechercheTerme.normaliser(terme))).toList();
					String reste = offre;
					for (String autre : englobants) {
						reste = new RechercheTerme(autre).effacer(reste);
					}
					return !englobants.isEmpty() && !new RechercheTerme(terme).trouve(reste);
				}).toList();
		if (exacts.removeAll(fragments)) {
			corriger(index, "terme présent seulement dans un terme plus long retiré : " + String.join(", ", fragments));
		}
	}

	static boolean duree(String terme) {
		return DUREE.matcher(terme).find();
	}

	static boolean categorieOutil(String terme) {
		return CATEGORIES_OUTIL.contains(RechercheTerme.normaliser(terme));
	}

	private static boolean termeCourt(String terme) {
		return terme.codePointCount(0, terme.length()) <= 30 && RechercheTerme.normaliser(terme).split(" ").length <= 3;
	}

	private static void ajouterExigence(List<Exigence> exigences, Exigence nouvelle, int index) {
		int taille = exigences.size();
		int position = taille;
		for (int i = 0; i < exigences.size();) {
			if (seRecoupent(exigences.get(i), nouvelle)) {
				nouvelle = fusionner(exigences.remove(i), nouvelle);
				position = Math.min(position, i);
				i = 0;
			} else {
				i++;
			}
		}
		if (position < taille) {
			corriger(index, "fusionnée avec une autre exigence");
		} else {
			String libelle = RechercheTerme.normaliser(nouvelle.libelle());
			if (exigences.stream().anyMatch(e -> RechercheTerme.normaliser(e.libelle()).equals(libelle))) {
				ignorer(index, "libellé en double");
				return;
			}
			if (nouvelle.categorie() == Categorie.SAVOIR_ETRE
					&& exigences.stream().filter(e -> e.categorie() == Categorie.SAVOIR_ETRE).count() == 3) {
				ignorer(index, "limite de 3 savoir-être");
				return;
			}
		}
		exigences.add(position, nouvelle);
	}

	private static boolean seRecoupent(Exigence a, Exigence b) {
		if (!technique(a.categorie()) || !technique(b.categorie())) {
			return false;
		}
		List<String> termesB = termesNormalises(b).toList();
		return termesNormalises(a).anyMatch(t -> termesB.stream().anyMatch(u -> contient(t, u) || contient(u, t)));
	}

	private static boolean technique(Categorie categorie) {
		return categorie == Categorie.OUTIL || categorie == Categorie.COMPETENCE;
	}

	private static Stream<String> termesNormalises(Exigence exigence) {
		return Stream.concat(exigence.termesOffre().stream(), exigence.variantes().stream()).map(RechercheTerme::normaliser);
	}

	private static boolean contient(String expression, String terme) {
		return Pattern.compile("(?<!" + BORD_MOT + ")" + Pattern.quote(terme) + "(?!" + BORD_MOT + ")")
				.matcher(expression).find();
	}

	private static Exigence fusionner(Exigence a, Exigence b) {
		Exigence courte = a.libelle().length() <= b.libelle().length() ? a : b;
		Importance importance = a.importance() == Importance.OBLIGATOIRE ? a.importance() : b.importance();
		List<String> exacts = distincts(Stream.concat(a.termesOffre().stream(), b.termesOffre().stream())).toList();
		List<String> variantes = distincts(Stream.concat(exacts.stream(),
				Stream.concat(a.variantes().stream(), b.variantes().stream())))
				.skip(Math.min(exacts.size(), MAX_TERMES_OFFRE)).limit(MAX_VARIANTES).toList();
		return new Exigence(courte.libelle(), courte.categorie(), importance,
				exacts.stream().limit(MAX_TERMES_OFFRE).toList(), variantes, null, null, null, List.of(), null);
	}

	private static Stream<String> distincts(Stream<String> termes) {
		Set<String> dejaVus = new HashSet<>();
		return termes.filter(t -> dejaVus.add(RechercheTerme.normaliser(t)));
	}

	private static void lireTermes(JsonNode brute, String champ, int index, Consumer<String> lire) {
		JsonNode noeud = brute.path(champ);
		if (noeud.isMissingNode() || noeud.isNull()) {
			return;
		}
		if (!noeud.isArray()) {
			corriger(index, champ + " ignoré car ce n’est pas un tableau");
			return;
		}
		for (JsonNode valeur : noeud) {
			String terme = valeur.stringValue("").strip();
			if (RechercheTerme.normaliser(terme).isEmpty() || terme.codePointCount(0, terme.length()) > 60) {
				corriger(index, champ + " : terme vide, non textuel ou trop long ignoré");
			} else if (TERMES_GENERIQUES.contains(RechercheTerme.normaliser(terme))) {
				corriger(index, champ + " : terme générique ignoré (« " + terme + " »)");
			} else {
				lire.accept(terme);
			}
		}
	}

	private static boolean ajouter(String terme, List<String> destination, Set<String> dejaVus, int limite,
			String champ, int index) {
		if (destination.size() == limite) {
			corriger(index, champ + " : terme ignoré car la limite est atteinte");
			return false;
		}
		if (!dejaVus.add(RechercheTerme.normaliser(terme))) {
			corriger(index, champ + " : terme en double ignoré");
			return false;
		}
		destination.add(terme);
		return true;
	}

	private static Integer entier(JsonNode noeud, String champ, int index, Predicate<Integer> valide) {
		JsonNode valeur = noeud.path(champ);
		if (valeur.isMissingNode() || valeur.isNull()) {
			return null;
		}
		if (valeur.isIntegralNumber() && valeur.canConvertToInt() && valide.test(valeur.intValue())) {
			return valeur.intValue();
		}
		corriger(index, champ + " invalide ou incompatible avec l’exigence");
		return null;
	}

	private static String option(JsonNode noeud, String champ, int index, Predicate<String> valide) {
		JsonNode valeur = noeud.path(champ);
		if (valeur.isMissingNode() || valeur.isNull()) {
			return null;
		}
		String code = texte(noeud, champ);
		if (valide.test(code)) {
			return code;
		}
		corriger(index, champ + " inconnu ou incompatible avec l’exigence");
		return null;
	}

	private static <T extends Enum<T>> T enumValide(Class<T> type, JsonNode noeud, String champ) {
		try {
			return Enum.valueOf(type, texte(noeud, champ));
		} catch (IllegalArgumentException erreur) {
			return null;
		}
	}

	private static void ignorer(int index, String raison) {
		LOG.warn("Grille : exigence {} ignorée ({})", index, raison);
	}

	private static void corriger(int index, String raison) {
		LOG.warn("Grille : exigence {} corrigée ({})", index, raison);
	}

	record Exigence(String libelle, Categorie categorie, Importance importance,
			List<String> termesOffre, List<String> variantes, Integer anneesMin, String niveauMin,
			Integer niveauEtudesMin, List<String> domaines, String permis) {}
}
