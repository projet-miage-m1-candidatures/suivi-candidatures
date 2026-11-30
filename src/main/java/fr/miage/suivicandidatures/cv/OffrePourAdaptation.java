package fr.miage.suivicandidatures.cv;

import java.util.List;
import java.util.function.Predicate;

import tools.jackson.databind.JsonNode;

public interface OffrePourAdaptation {

	Contexte lire(Long candidatId, Long analyseId, JsonNode contenuCv);

	record Contexte(OffreCible offre, Predicate<String> ajouteUnTermeAbsent) {}

	record OffreCible(String intitule, String entreprise, String texte, List<ExigenceCible> exigences) {}

	record ExigenceCible(String libelle, String categorie, String importance, String statut,
			List<String> termesOffre, List<String> termesAbsents, String commentaire) {}
}
