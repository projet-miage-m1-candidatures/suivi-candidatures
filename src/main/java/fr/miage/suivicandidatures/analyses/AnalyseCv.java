package fr.miage.suivicandidatures.analyses;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import fr.miage.suivicandidatures.analyses.DemandeAnalyse.OffreDemandee;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Resultat;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.json.JsonMapper;

@Entity
@Table(name = "analyse_cv")
class AnalyseCv {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private Long utilisateurId;

	private Long cvId;

	@Column(nullable = false, length = 120)
	private String cvTitre;

	@Column(nullable = false, length = 2)
	private String cvLangue;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private String cvContenu;

	private Long offreId;

	@Column(nullable = false, length = 200)
	private String offreIntitule;

	@Column(nullable = false, length = 200)
	private String offreEntreprise;

	@Column(length = 200)
	private String offreLieu;

	@Column(length = 1000)
	private String offreUrl;

	@Column(nullable = false, columnDefinition = "text")
	private String offreTexte;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private String rapport;

	@Column(nullable = false)
	private short score;

	@Column(nullable = false)
	private Instant dateCreation;

	protected AnalyseCv() {}

	AnalyseCv(Long candidatId, Instantane cv, OffreDemandee offre, Resultat resultat, JsonMapper json) {
		utilisateurId = candidatId;
		cvId = cv.id();
		cvTitre = cv.titre();
		cvLangue = cv.langue();
		cvContenu = json.writeValueAsString(cv.contenu());
		offreId = offre.offreId();
		offreIntitule = offre.intitule();
		offreEntreprise = offre.entreprise();
		offreLieu = offre.lieu();
		offreUrl = offre.url();
		offreTexte = offre.texte();
		rapport = json.writeValueAsString(resultat);
		score = (short) CalculScore.total(resultat.detailScore());
		dateCreation = Instant.now().truncatedTo(ChronoUnit.MICROS);
	}

	Long cvId() {
		return cvId;
	}

	Long offreId() {
		return offreId;
	}

	/** Contenu du CV au moment de l'analyse (JSON). */
	String cvContenu() {
		return cvContenu;
	}

	void lierSources(Long cvId, Long offreId) {
		this.cvId = cvId;
		this.offreId = offreId;
	}

	RapportAnalyse restituer(JsonMapper json) {
		Resultat resultat = json.readValue(rapport, Resultat.class);
		var cv = new RapportAnalyse.Cv(cvId, cvTitre, cvLangue);
		var offre = new RapportAnalyse.Offre(offreId, offreIntitule, offreEntreprise, offreLieu, offreUrl, offreTexte);
		return new RapportAnalyse(id, dateCreation, cv, offre, score, CalculScore.niveau(score),
				resultat.resume(), resultat.pointsForts(), resultat.manques(), resultat.exigences(), resultat.motsCles(),
				resultat.actions(), resultat.reecritures(), resultat.questions(), resultat.ats(), resultat.detailScore(), resultat.dateCalcul());
	}
}
