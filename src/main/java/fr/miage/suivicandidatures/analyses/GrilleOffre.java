package fr.miage.suivicandidatures.analyses;

import static fr.miage.suivicandidatures.analyses.VerificationAnalyse.reponseIllisible;
import static fr.miage.suivicandidatures.analyses.VerificationAnalyse.texte;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import tools.jackson.databind.JsonNode;

final class GrilleOffre {

	static final List<Integer> NIVEAUX_ETUDES = List.of(-1, 0, 2, 3, 5, 8);
	static final List<String> NIVEAUX_LANGUE = List.of("A1", "A2", "B1", "B2", "C1", "C2");
	static final Set<String> PERMIS = Set.of("AM", "A1", "A2", "A", "B", "BE", "C1", "C1E", "C", "CE", "D1", "D1E", "D", "DE");

	private GrilleOffre() {}

	static List<Exigence> verifier(JsonNode reponse, String offre) {
		JsonNode brutes = reponse.path("exigences");
		if (!brutes.isArray() || brutes.size() < 3 || brutes.size() > 15) {
			throw reponseIllisible();
		}
		List<Exigence> exigences = brutes.valueStream().map(brute -> lire(brute, offre)).toList();
		long libelles = exigences.stream().map(e -> RechercheTerme.normaliser(e.libelle())).distinct().count();
		if (libelles != exigences.size()
				|| exigences.stream().filter(e -> e.categorie() == Categorie.SAVOIR_ETRE).count() > 3) {
			throw reponseIllisible();
		}
		return exigences;
	}

	private static Exigence lire(JsonNode brute, String offre) {
		String libelle = texte(brute, "libelle");
		Categorie categorie = enumValide(Categorie.class, brute, "categorie");
		Importance importance = enumValide(Importance.class, brute, "importance");
		Integer annees = entier(brute, "anneesMin");
		Integer etudes = entier(brute, "niveauEtudesMin");
		String niveau = option(brute, "niveauMin", NIVEAUX_LANGUE);
		String permis = option(brute, "permis", PERMIS);
		List<String> domaines = termes(brute.path("domaines"), 4, new HashSet<>());
		if (libelle.isEmpty() || libelle.length() > 120 || categorie == Categorie.METHODE || categorie == Categorie.AUTRE
				|| annees != null && (categorie != Categorie.EXPERIENCE || annees < 1)
				|| etudes != null && (categorie != Categorie.FORMATION || !NIVEAUX_ETUDES.contains(etudes))
				|| niveau != null && categorie != Categorie.LANGUE
				|| (!domaines.isEmpty() || permis != null) && categorie != Categorie.FORMATION
				|| etudes != null && permis != null) {
			throw reponseIllisible();
		}
		Set<String> dejaVus = new HashSet<>();
		List<String> exacts = new ArrayList<>();
		List<String> variantes = new ArrayList<>();
		for (String terme : termes(brute.path("termesOffre"), 4, dejaVus)) {
			(new RechercheTerme(terme).trouve(offre) ? exacts : variantes).add(terme);
		}
		for (String variante : termes(brute.path("variantes"), 6, dejaVus)) {
			if (!new RechercheTerme(variante).trouve(offre)) {
				variantes.add(variante);
			}
		}
		if (variantes.size() > 6 || exacts.isEmpty() && annees == null) {
			throw reponseIllisible();
		}
		return new Exigence(libelle, categorie, importance, List.copyOf(exacts), List.copyOf(variantes),
				annees, niveau, etudes, domaines, permis);
	}

	private static List<String> termes(JsonNode noeud, int max, Set<String> dejaVus) {
		if (noeud.isMissingNode() || noeud.isNull()) {
			return List.of();
		}
		if (!noeud.isArray() || noeud.size() > max) {
			throw reponseIllisible();
		}
		return noeud.valueStream().map(v -> {
			String terme = v.stringValue("").strip();
			String normalise = RechercheTerme.normaliser(terme);
			if (normalise.isEmpty() || terme.length() > 60 || !dejaVus.add(normalise)) {
				throw reponseIllisible();
			}
			return terme;
		}).toList();
	}

	private static Integer entier(JsonNode noeud, String champ) {
		JsonNode valeur = noeud.path(champ);
		if (valeur.isMissingNode() || valeur.isNull()) {
			return null;
		}
		if (!valeur.isIntegralNumber() || !valeur.canConvertToInt()) {
			throw reponseIllisible();
		}
		return valeur.intValue();
	}

	private static String option(JsonNode noeud, String champ, Collection<String> valeurs) {
		JsonNode valeur = noeud.path(champ);
		if (valeur.isMissingNode() || valeur.isNull()) {
			return null;
		}
		String code = texte(noeud, champ);
		if (!valeurs.contains(code)) {
			throw reponseIllisible();
		}
		return code;
	}

	private static <T extends Enum<T>> T enumValide(Class<T> type, JsonNode noeud, String champ) {
		try {
			return Enum.valueOf(type, texte(noeud, champ));
		} catch (IllegalArgumentException erreur) {
			throw reponseIllisible();
		}
	}

	record Exigence(String libelle, Categorie categorie, Importance importance,
			List<String> termesOffre, List<String> variantes, Integer anneesMin, String niveauMin,
			Integer niveauEtudesMin, List<String> domaines, String permis) {}
}
