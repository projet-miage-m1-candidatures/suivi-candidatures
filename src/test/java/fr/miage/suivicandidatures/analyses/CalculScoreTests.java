package fr.miage.suivicandidatures.analyses;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Ats;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Critere;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Experience;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Fiche;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.MotCle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Niveau;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Regle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CalculScoreTests {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void arronditChaqueNotePuisChaqueCritereEtCalculeLeGainSurLeStatutSeul() {
		var contenu = json.readTree("""
				{"identite":{"titre":"Data engineer","email":"alex@example.test"},
				 "experiences":[{"realisations":["Traité 42 dossiers","Livré le flux","Écrit la documentation"]}]}
				""");
		var ats = LectureAts.lire(new Instantane(1L, "CV", "FR", contenu, 1, false), new TexteCv(contenu));
		var cible = exigence("e3", Statut.MANQUANTE);
		var exigences = List.of(exigence("e1", Statut.PROUVEE), exigence("e2", Statut.PARTIELLE), cible);
		var mots = List.of(new MotCle("SQL", true), new MotCle("Spark", false), new MotCle("PySpark", false));
		var details = CalculScore.calculer(exigences, mots, ats, "Data engineer junior");

		assertThat(details).extracting(Critere::poids).containsExactly(35, 20, 15, 10, 10, 10);
		assertThat(details).extracting(Critere::note).containsExactly(50, 33, 83, 50, 67, 100);
		assertThat(details).extracting(Critere::points).containsExactly(18, 7, 12, 5, 7, 10);
		assertThat(details).allSatisfy(critere -> assertThat(critere.calcul().size()).isBetween(2, 4));
		assertThat(CalculScore.total(details)).isEqualTo(59);
		assertThat(CalculScore.gain(exigences, cible)).isEqualTo(11);
		assertThat(CalculScore.niveau(49)).isEqualTo(Niveau.A_RETRAVAILLER);
		assertThat(CalculScore.niveau(50)).isEqualTo(Niveau.A_RENFORCER);
		assertThat(CalculScore.niveau(74)).isEqualTo(Niveau.A_RENFORCER);
		assertThat(CalculScore.niveau(75)).isEqualTo(Niveau.PRET);
	}

	@Test
	void attribueCentAuxCriteresVidesSaufAuxResultatsMesurables() {
		var contenu = json.readTree("""
				{"identite":{"titre":"Lead Data Engineer junior","email":"a@example.test","telephone":"0100000000"}}
				""");
		var ats = LectureAts.lire(new Instantane(1L, "CV", "FR", contenu, 1, false), new TexteCv(contenu));
		var details = CalculScore.calculer(List.of(), List.of(), ats, "data engineer");
		assertThat(details).extracting(Critere::note).containsExactly(100, 100, 100, 100, 0, 100);
		assertThat(CalculScore.total(details)).isEqualTo(90);
	}

	@Test
	void accordeLesLibellesDuCalculAuSingulierEtAuPluriel() {
		var regleNonRespectee = new Regle("Règle", "Problème");
		var ats = new Ats("PDF texte", 1, 0, List.of(),
				List.of(new Regle("Règle respectée", null), regleNonRespectee, regleNonRespectee,
						regleNonRespectee, regleNonRespectee, regleNonRespectee),
				new Fiche("Alex", "Data engineer", null, null, null, List.of()),
				List.of(new Experience("", "", "", "", List.of("Traité 42 dossiers", "Livré le flux", "Écrit la documentation"))),
				List.of(), List.of(), List.of());
		var mots = List.of(new MotCle("SQL", true), new MotCle("Spark", false),
				new MotCle("PySpark", false), new MotCle("Airflow", false));
		var premiere = exigence("e1", Statut.PROUVEE);
		var seconde = exigence("e2", Statut.PROUVEE);

		var details = CalculScore.calculer(List.of(premiere), mots, ats, "Data engineer");
		assertThat(details.getFirst().calcul().getFirst()).startsWith("1 prouvée × 1");
		assertThat(details.stream().flatMap(c -> c.calcul().stream()))
				.contains("1 mot-clé présent sur 4", "1 règle respectée sur 6", "1 réalisation chiffrée sur 3");

		var plusieurs = CalculScore.calculer(List.of(premiere, seconde), mots, ats, "Data engineer");
		assertThat(plusieurs.getFirst().calcul().getFirst()).startsWith("2 prouvées × 1");
	}

	private static Exigence exigence(String id, Statut statut) {
		return new Exigence(id, id, Categorie.OUTIL, Importance.OBLIGATOIRE, statut, null, null, List.of("Spark"), "");
	}
}
