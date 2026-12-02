package fr.miage.suivicandidatures.analyses;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import fr.miage.suivicandidatures.analyses.DemandeAnalyse.OffreDemandee;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.MotCle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Resultat;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Resume;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import fr.miage.suivicandidatures.cv.CvPourAnalyse;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import fr.miage.suivicandidatures.offres.OffreService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
class AnalyseService {

	private static final Logger LOG = LoggerFactory.getLogger(AnalyseService.class);

	private final AnalyseCvRepository analyses;
	private final GrillesOffre grilles;
	private final CvPourAnalyse cvs;
	private final OffreService offres;
	private final AssistantIa assistant;
	private final JsonMapper json;

	AnalyseService(AnalyseCvRepository analyses, GrillesOffre grilles, CvPourAnalyse cvs,
			OffreService offres, AssistantIa assistant, JsonMapper json) {
		this.analyses = analyses;
		this.grilles = grilles;
		this.cvs = cvs;
		this.offres = offres;
		this.assistant = assistant;
		this.json = json;
	}

	RapportAnalyse creer(Long candidat, DemandeAnalyse demande) {
		OffreDemandee offre = demande.offre();
		// Le candidat est passé en paramètre : en arrière-plan, la session n'est pas lisible (404 si l'offre n'est pas à lui).
		if (offre.offreId() != null) {
			offres.trouverPour(offre.offreId(), candidat);
		}
		Instantane cv = cvs.charger(candidat, demande.cvId());
		LocalDate dateCalcul = LocalDate.now();
		var grille = grilles.obtenir(candidat, cv.langue(), offre.texte(), () -> demander("extraction", PromptAnalyseCv.EXTRACTION,
				PromptAnalyseCv.messageExtraction(json, cv.langue(), offre.texte()), objet -> GrilleOffre.verifier(objet, offre.texte())));
		TexteCv texte = new TexteCv(cv.contenu());
		var evaluation = new EvaluationExigences(cv.contenu(), texte, dateCalcul);
		var evaluees = evaluation.evaluerGrille(grille);
		var ats = LectureAts.lire(cv, texte);
		var details = CalculScore.calculer(evaluees, grille, ats, offre.intitule(), cv.contenu());
		var plan = VerificationAnalyse.calculerActions(evaluees, grille);
		JsonNode reponse = demander("rédaction", PromptAnalyseCv.REDACTION,
				PromptAnalyseCv.messageRedaction(json, cv, offre, evaluees, grille, plan), Function.identity());
		var exigences = VerificationAnalyse.redigerExigences(reponse, evaluees, cv.langue());
		Resultat resultat = new Resultat(VerificationAnalyse.texte(reponse, "resume"),
				VerificationAnalyse.pointsForts(exigences), VerificationAnalyse.manques(exigences), exigences,
				motsCles(exigences, grille), VerificationAnalyse.redigerActions(reponse, plan, exigences, cv.langue()),
				VerificationAnalyse.verifierReecritures(reponse, cv, texte, exigences),
				VerificationAnalyse.verifierQuestions(reponse, exigences), ats, details, dateCalcul);
		return analyses.enregistrer(new AnalyseCv(candidat, cv, offre, resultat, json)).restituer(json);
	}

	List<Resume> lister(Long candidat) {
		return analyses.findAllByUtilisateurIdOrderByDateCreationDescIdDesc(candidat).stream()
				.map(ligne -> new Resume(ligne.getId(), ligne.getDateCreation(), ligne.getScore(),
						CalculScore.niveau(ligne.getScore()), ligne.getCvId(), ligne.getCvTitre(), ligne.getOffreId(),
						ligne.getOffreIntitule(), ligne.getOffreEntreprise()))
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

	private static List<MotCle> motsCles(List<Exigence> exigences, List<GrilleOffre.Exigence> grille) {
		Map<String, MotCle> mots = new LinkedHashMap<>();
		for (int i = 0; i < exigences.size(); i++) {
			Exigence e = exigences.get(i);
			if (!CalculScore.compteDansLesMotsCles(e, grille.get(i))) {
				continue;
			}
			for (String terme : e.termesOffre()) {
				mots.putIfAbsent(terme, new MotCle(terme, !e.termesAbsents().contains(terme)));
			}
		}
		return List.copyOf(mots.values());
	}

	private <T> T demander(String etape, String consignes, String demande, Function<JsonNode, T> verifier) {
		for (int essai = 1; essai <= 2; essai++) {
			JsonNode objet = lireObjet(assistant.genererJson(consignes, demande), etape, essai);
			if (objet != null) {
				try {
					return verifier.apply(objet);
				} catch (ApiException erreur) {
					if (essai == 2) {
						throw erreur;
					}
				}
			}
		}
		throw VerificationAnalyse.reponseIllisible();
	}

	private JsonNode lireObjet(String reponse, String etape, int essai) {
		if (reponse == null || reponse.isBlank()) {
			LOG.warn("Analyse ({}, essai {}) : JSON illisible", etape, essai);
			return null;
		}
		String texte = reponse.strip();
		if (texte.startsWith("```") && texte.endsWith("```") && texte.indexOf('\n') >= 0) {
			texte = texte.substring(texte.indexOf('\n') + 1, texte.length() - 3).strip();
		}
		try {
			JsonNode objet = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(texte);
			if (objet == null || objet.isMissingNode()) {
				LOG.warn("Analyse ({}, essai {}) : JSON illisible", etape, essai);
			} else if (objet.isObject()) {
				return objet;
			} else {
				LOG.warn("Analyse ({}, essai {}) : pas un objet", etape, essai);
			}
		} catch (JacksonException erreur) {
			LOG.warn("Analyse ({}, essai {}) : JSON illisible", etape, essai);
		}
		return null;
	}

	private static ApiException introuvable() {
		return new ApiException(HttpStatus.NOT_FOUND, "Ce rapport d'analyse n'existe pas.");
	}
}
