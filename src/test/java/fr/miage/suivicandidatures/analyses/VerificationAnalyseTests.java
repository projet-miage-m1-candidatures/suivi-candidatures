package fr.miage.suivicandidatures.analyses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Action;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Priorite;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class VerificationAnalyseTests {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void valideUneGrilleCourteEtDeplaceUnTermeAbsentVersLesVariantes() {
		String grille = """
				{"exigences":[
				  {"libelle":"Tableurs","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Excel","Calc"]},
				  {"libelle":"Organisation","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["organisation"]},
				  {"libelle":"Permis B","categorie":"FORMATION","importance":"OBLIGATOIRE","termesOffre":["permis B"],"permis":"B"}
				]}
				""";
		String offre = "Permis B, Excel et organisation";
		assertThat(GrilleOffre.verifier(json.readTree(grille), offre)).hasSize(3)
				.first().satisfies(e -> {
					assertThat(e.termesOffre()).containsExactly("Excel");
					assertThat(e.variantes()).containsExactly("Calc");
				});
		assertThatThrownBy(() -> GrilleOffre.verifier(json.readTree(grille), "Permis B et organisation"))
				.isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> GrilleOffre.verifier(json.readTree(grille.replace("Calc", "EXCEL")), offre))
				.isInstanceOf(ApiException.class);
		var quatre = json.readTree(grille.replace("OUTIL", "SAVOIR_ETRE").replace("FORMATION", "SAVOIR_ETRE")
				.replace(",\"permis\":\"B\"", ""));
		((tools.jackson.databind.node.ArrayNode) quatre.path("exigences")).addObject()
				.put("libelle", "Autonomie").put("categorie", "SAVOIR_ETRE").put("importance", "SOUHAITEE")
				.putArray("termesOffre").add("autonomie");
		assertThatThrownBy(() -> GrilleOffre.verifier(quatre, offre + " et autonomie")).isInstanceOf(ApiException.class);
	}

	@Test
	void lieLesReecrituresAuxExigencesNonProuveesEtVerifieLeTexteExistant() {
		var contenu = json.readTree("""
				{"projets":[{"titre":"Entrepôt","description":"Chargements automatisés avec Airflow"}]}
				""");
		var cv = new Instantane(1L, "CV", "FR", contenu, 1, false);
		var texte = new TexteCv(contenu);
		var evaluation = new EvaluationExigences(contenu, texte, LocalDate.of(2026, 11, 29));
		var grille = List.of(outil("ETL", "OBLIGATOIRE"), outil("Airflow", "SOUHAITEE"));
		var exigences = IntStream.range(0, grille.size()).mapToObj(i -> evaluation.evaluer(i, grille.get(i))).toList();
		var reponse = json.readTree("""
				{"reecritures":[
				  {"chemin":"projets.0.description","avant":"Chargements","apres":"Piloté les chargements","exigences":["ETL"]},
				  {"chemin":"projets.0.description","avant":"Chargements automatisés avec Airflow",
				   "apres":"Géré 999","exigences":["ETL"]},
				  {"chemin":"projets.0.description","avant":"Chargements automatisés avec Airflow",
				   "apres":"Piloté les chargements de 999 flux","exigences":["ETL","Airflow","Inventé"]},
				  {"chemin":"projets.0.description","avant":"Chargements automatisés avec Airflow",
				   "apres":"Piloté les chargements avec Airflow","exigences":["Airflow"]}
				],"questions":[
				  {"exigenceId":"e1","questions":["A ?","B ?"]},
				  {"exigenceId":"e1","questions":["B ?","C ?","D ?"]},
				  {"exigenceId":"e9","questions":["À retirer ?"]}
				]}
				""");
		assertThat(VerificationAnalyse.verifierReecritures(reponse, cv, texte, exigences)).singleElement().satisfies(r -> {
			assertThat(r.section()).isEqualTo("Entrepôt");
			assertThat(r.apres()).isEqualTo("Piloté les chargements de [nombre] flux");
			assertThat(r.exigences()).containsExactly("ETL");
		});
		assertThat(VerificationAnalyse.verifierQuestions(reponse, exigences)).singleElement()
				.satisfies(q -> assertThat(q.questions()).containsExactly("A ?", "B ?", "C ?"));
	}

	@Test
	void trieEtLimiteLesActionsSansDependreDesConseilsIa() {
		var cv = json.readTree("""
				{"competences":[{"elements":["Canva"]}]}
				""");
		var grille = List.of(outil("Analyse", "SOUHAITEE"), outil("Canva", "OBLIGATOIRE"),
				outil("Excel", "OBLIGATOIRE"), outil("Rédaction", "OBLIGATOIRE"), outil("Autonomie", "SOUHAITEE"),
				outil("Organisation", "SOUHAITEE"), outil("Planification", "SOUHAITEE"), outil("Gestion", "SOUHAITEE"));
		var evaluation = new EvaluationExigences(cv, new TexteCv(cv), LocalDate.of(2026, 11, 29));
		var exigences = IntStream.range(0, grille.size()).mapToObj(i -> evaluation.evaluer(i, grille.get(i))).toList();
		var actions = VerificationAnalyse.calculerActions(exigences, grille);
		assertThat(actions).extracting(Action::exigenceId).containsExactly("e3", "e4", "e2", "e1", "e5", "e6");
		assertThat(actions.getFirst().priorite()).isEqualTo(Priorite.HAUTE);
		assertThat(actions.get(2).priorite()).isEqualTo(Priorite.HAUTE);
		assertThat(actions.get(3).priorite()).isEqualTo(Priorite.MOYENNE);
		assertThat(actions).allSatisfy(a -> assertThat(a.etape()).isEqualTo(2));

		var reponse = json.readTree("""
				{"conseils":[{"exigenceId":"e99","titre":"Inventé"},{"exigenceId":"e4","titre":"Préciser les travaux de rédaction"}]}
				""");
		var redigees = VerificationAnalyse.redigerActions(reponse, actions, exigences, "FR");
		assertThat(redigees).extracting(Action::exigenceId).isEqualTo(actions.stream().map(Action::exigenceId).toList());
		assertThat(redigees.get(1).titre()).isEqualTo("Préciser les travaux de rédaction");
	}

	private static GrilleOffre.Exigence outil(String libelle, String importance) {
		return new GrilleOffre.Exigence(libelle, RapportAnalyse.Categorie.OUTIL,
				RapportAnalyse.Importance.valueOf(importance), List.of(libelle), List.of(),
				null, null, null, List.of(), null);
	}
}
