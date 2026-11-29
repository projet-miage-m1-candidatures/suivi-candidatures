package fr.miage.suivicandidatures.analyses;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import fr.miage.suivicandidatures.analyses.DemandeAnalyse.OffreDemandee;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.MotCle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Resultat;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Resume;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import fr.miage.suivicandidatures.cv.CvPourAnalyse;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import fr.miage.suivicandidatures.offres.OffreIntrouvableException;
import fr.miage.suivicandidatures.offres.OffreRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
class AnalyseService {

	private final AnalyseCvRepository analyses;
	private final GrillesOffre grilles;
	private final CvPourAnalyse cvs;
	private final OffreRepository offres;
	private final AssistantIa assistant;
	private final JsonMapper json;

	AnalyseService(AnalyseCvRepository analyses, GrillesOffre grilles, CvPourAnalyse cvs,
			OffreRepository offres, AssistantIa assistant, JsonMapper json) {
		this.analyses = analyses;
		this.grilles = grilles;
		this.cvs = cvs;
		this.offres = offres;
		this.assistant = assistant;
		this.json = json;
	}

	RapportAnalyse creer(Long candidat, DemandeAnalyse demande) {
		OffreDemandee offre = demande.offre();
		if (offre.offreId() != null && !offres.existsById(offre.offreId())) {
			throw new OffreIntrouvableException(offre.offreId());
		}
		Instantane cv = cvs.charger(candidat, demande.cvId());
		LocalDate dateCalcul = LocalDate.now();
		var grille = grilles.obtenir(candidat, offre.texte(), () -> GrilleOffre.verifier(
				demander(PromptAnalyseCv.EXTRACTION, PromptAnalyseCv.extraction(json, cv.langue(), offre.texte())),
				offre.texte()));
		TexteCv texte = new TexteCv(cv.contenu());
		var evaluation = new EvaluationExigences(cv.contenu(), texte, dateCalcul);
		var evaluees = IntStream.range(0, grille.size()).mapToObj(i -> evaluation.evaluer(i, grille.get(i))).toList();
		var ats = LectureAts.lire(cv, texte);
		var details = CalculScore.calculer(evaluees, grille, ats, offre.intitule(), cv.contenu());
		var plan = VerificationAnalyse.calculerActions(evaluees, grille);
		JsonNode reponse = demander(PromptAnalyseCv.REDACTION, PromptAnalyseCv.redaction(json, cv, offre, evaluees, grille, plan));
		var exigences = VerificationAnalyse.redigerExigences(reponse, evaluees, cv.langue());
		Resultat resultat = new Resultat(VerificationAnalyse.texte(reponse, "resume"),
				VerificationAnalyse.pointsForts(exigences), VerificationAnalyse.manques(exigences), exigences,
				motsCles(exigences), VerificationAnalyse.redigerActions(reponse, plan, exigences, cv.langue()),
				VerificationAnalyse.verifierReecritures(reponse, cv, texte, exigences),
				VerificationAnalyse.verifierQuestions(reponse, exigences), ats, details, dateCalcul);
		return analyses.enregistrer(new AnalyseCv(candidat, cv, offre, resultat, json)).restituer(json);
	}

	List<Resume> lister(Long candidat) {
		return analyses.findAllByUtilisateurIdOrderByDateCreationDescIdDesc(candidat).stream()
				.map(ligne -> new Resume(ligne.getId(), ligne.getDateCreation(), ligne.getScore(),
						CalculScore.niveau(ligne.getScore()), ligne.getCvTitre(), ligne.getOffreIntitule(),
						ligne.getOffreEntreprise()))
				.toList();
	}

	RapportAnalyse lire(Long candidat, Long id) {
		return analyses.findByIdAndUtilisateurId(id, candidat).orElseThrow(AnalyseService::introuvable).restituer(json);
	}

	void supprimer(Long candidat, Long id) {
		if (analyses.supprimer(id, candidat) == 0) {
			throw introuvable();
		}
	}

	private static List<MotCle> motsCles(List<Exigence> exigences) {
		Map<String, MotCle> mots = new LinkedHashMap<>();
		for (Exigence e : exigences) {
			for (String terme : e.termesOffre()) {
				mots.putIfAbsent(terme, new MotCle(terme, !e.termesAbsents().contains(terme)));
			}
		}
		return List.copyOf(mots.values());
	}

	private JsonNode demander(String consignes, String demande) {
		String reponse = assistant.generer(consignes, demande);
		if (reponse == null) {
			throw VerificationAnalyse.reponseIllisible();
		}
		String texte = reponse.strip();
		if (texte.startsWith("```") && texte.endsWith("```") && texte.indexOf('\n') >= 0) {
			texte = texte.substring(texte.indexOf('\n') + 1, texte.length() - 3).strip();
		}
		try {
			JsonNode objet = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(texte);
			if (objet != null && objet.isObject()) {
				return objet;
			}
		} catch (JacksonException erreur) {
			throw VerificationAnalyse.reponseIllisible();
		}
		throw VerificationAnalyse.reponseIllisible();
	}

	private static ApiException introuvable() {
		return new ApiException(HttpStatus.NOT_FOUND, "Ce rapport d'analyse n'existe pas.");
	}
}
