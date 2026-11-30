package fr.miage.suivicandidatures.analyses;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.cv.OffrePourAdaptation;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
class OffrePourAdaptationService implements OffrePourAdaptation {

	private final AnalyseCvRepository analyses;
	private final GrillesOffre grilles;
	private final JsonMapper json;

	OffrePourAdaptationService(AnalyseCvRepository analyses, GrillesOffre grilles, JsonMapper json) {
		this.analyses = analyses;
		this.grilles = grilles;
		this.json = json;
	}

	@Override
	public Contexte lire(Long candidatId, Long analyseId, JsonNode contenuCv) {
		RapportAnalyse rapport = analyses.findByIdAndUtilisateurId(analyseId, candidatId)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Ce rapport d'analyse est introuvable."))
				.restituer(json);
		var offre = rapport.offre();
		TexteCv texteCv = new TexteCv(contenuCv);
		List<Exigence> exigences = grilles.lire(candidatId, offre.texte())
				.map(grille -> new EvaluationExigences(contenuCv, texteCv, LocalDate.now()).evaluerGrille(grille))
				.orElse(rapport.exigences());
		List<ExigenceCible> cibles = IntStream.range(0, exigences.size())
				.filter(i -> CalculScore.evaluable(exigences.get(i)))
				.mapToObj(i -> cible(exigences.get(i), rapport.exigences(), i))
				.toList();
		List<RechercheTerme> termesInterdits = exigences.stream()
				.filter(CalculScore::evaluable)
				.filter(e -> e.statut() == Statut.MANQUANTE)
				.flatMap(e -> termesOffre(e).stream())
				.distinct()
				.filter(terme -> !texteCv.contientMotCle(terme))
				.map(RechercheTerme::new)
				.toList();
		return new Contexte(new OffreCible(offre.intitule(), offre.entreprise(), offre.texte(), cibles),
				texte -> termesInterdits.stream().anyMatch(terme -> terme.trouve(texte)));
	}

	private static ExigenceCible cible(Exigence exigence, List<Exigence> archive, int index) {
		String commentaire = "";
		if (index < archive.size()) {
			Exigence precedente = archive.get(index);
			if (exigence.libelle().equals(precedente.libelle()) && exigence.statut() == precedente.statut()) {
				commentaire = precedente.commentaire();
			}
		}
		return new ExigenceCible(exigence.libelle(), exigence.categorie().name(), exigence.importance().name(),
				exigence.statut().name(), termesOffre(exigence), termesAbsents(exigence), commentaire);
	}

	private static List<String> termesOffre(Exigence exigence) {
		return Objects.requireNonNullElseGet(exigence.termesOffre(), () -> termesAbsents(exigence));
	}

	private static List<String> termesAbsents(Exigence exigence) {
		// Les rapports antérieurs aux grilles ne stockaient que les mots-clés absents.
		return Objects.requireNonNullElseGet(exigence.termesAbsents(),
				() -> Objects.requireNonNullElse(exigence.motsClesAbsents(), List.of()));
	}
}
