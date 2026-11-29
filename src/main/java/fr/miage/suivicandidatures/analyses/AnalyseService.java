package fr.miage.suivicandidatures.analyses;

import java.util.List;

import fr.miage.suivicandidatures.analyses.DemandeAnalyse.OffreDemandee;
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
	private final CvPourAnalyse cvs;
	private final OffreRepository offres;
	private final AssistantIa assistant;
	private final JsonMapper json;

	AnalyseService(AnalyseCvRepository analyses, CvPourAnalyse cvs, OffreRepository offres, AssistantIa assistant,
			JsonMapper json) {
		this.analyses = analyses;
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
		JsonNode reponse = demander(cv, offre);
		TexteCv texte = new TexteCv(cv.contenu());
		var verification = VerificationAnalyse.verifierExigences(reponse, texte, cv.langue());
		var exigences = verification.exigences();
		var reecritures = VerificationAnalyse.verifierReecritures(reponse, cv, texte);
		var ats = LectureAts.lire(cv, texte);
		var details = CalculScore.calculer(exigences, verification.motsCles(), ats, offre.intitule());
		Resultat resultat = new Resultat(
				VerificationAnalyse.texte(reponse, "resume"), VerificationAnalyse.liste(reponse.path("pointsForts")),
				VerificationAnalyse.liste(reponse.path("manques")), exigences, verification.motsCles(),
				VerificationAnalyse.verifierActions(reponse, exigences, reecritures), reecritures,
				VerificationAnalyse.verifierQuestions(reponse, exigences), ats, details);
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

	private JsonNode demander(Instantane cv, OffreDemandee offre) {
		String reponse = assistant.generer(PromptAnalyseCv.CONSIGNES, PromptAnalyseCv.demande(json, cv, offre));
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
