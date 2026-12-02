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
		// Une offre courte garde ses deux exigences ; seule une grille vide est illisible.
		assertThat(GrilleOffre.verifier(json.readTree(grille), "Permis B et organisation")).hasSize(2);
		assertThatThrownBy(() -> GrilleOffre.verifier(json.readTree(grille), "Salaire attractif"))
				.isInstanceOf(ApiException.class);
		assertThat(GrilleOffre.verifier(json.readTree(grille.replace("Calc", "EXCEL")), offre))
				.first().satisfies(e -> {
					assertThat(e.termesOffre()).containsExactly("Excel");
					assertThat(e.variantes()).isEmpty();
				});
	}

	@Test
	void retireLesMotsDeCategorieQuandLOffreNommeDesOutilsPrecis() {
		var grille = json.readTree("""
				{"exigences":[
				  {"libelle":"Outils ETL","categorie":"OUTIL","importance":"OBLIGATOIRE",
				   "termesOffre":["ETL","BigL","BigLoader","BDI"],"variantes":["cloud","Talend"]},
				  {"libelle":"Cloud","categorie":"OUTIL","importance":"SOUHAITEE","termesOffre":["cloud"]},
				  {"libelle":"SQL","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["SQL"]}
				]}
				""");
		var exigences = GrilleOffre.verifier(grille, "Outils ETL BigL, BigLoader et BDI ; SQL ; cloud apprécié.");
		assertThat(exigences.getFirst().termesOffre()).containsExactly("BigL", "BigLoader", "BDI");
		assertThat(exigences.getFirst().variantes()).containsExactly("Talend");
		assertThat(exigences.get(1).termesOffre()).as("sans outil précis, la catégorie reste").containsExactly("cloud");
	}

	@Test
	void retireUnTermeQueLOffreNEcritQueDansUnTermePlusLong() {
		var grille = json.readTree("""
				{"exigences":[
				  {"libelle":"Docker","categorie":"OUTIL","importance":"OBLIGATOIRE",
				   "termesOffre":["Docker","Docker Compose","Compose"]},
				  {"libelle":"SQL","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["SQL"]},
				  {"libelle":"Python","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Python"]}
				]}
				""");
		var exigences = GrilleOffre.verifier(grille, "Docker et Docker Compose, SQL, Python.");
		assertThat(exigences.getFirst().termesOffre()).as("« Docker » est aussi écrit seul").containsExactly("Docker", "Docker Compose");
	}

	@Test
	void conserveLesPremiersTermesValidesEtNettoieLesChampsInvalides() {
		var grille = json.readTree("""
				{"exigences":[
				  {"libelle":"Outils du poste %s","categorie":"OUTIL","importance":"OBLIGATOIRE",
				   "termesOffre":["", "Excel", "EXCEL", "%s", "Calc", "Numbers", "Tableau", "Metabase"],
				   "variantes":["Excel","Metabase","Word","word","Writer","Pages","PowerPoint","Keynote","Impress","Visio"],
				   "niveauMin":"B2","permis":"B","domaines":["bureautique"]},
				  {"libelle":"Études","categorie":"FORMATION","importance":"OBLIGATOIRE",
				   "termesOffre":["Diplôme"],"niveauEtudesMin":4,"permis":"INCONNU"},
				  {"libelle":"Anglais","categorie":"LANGUE","importance":"SOUHAITEE","termesOffre":["anglais"],"niveauMin":"Z1"}
				]}
				""".formatted("X".repeat(120), "X".repeat(61)));
		var exigences = GrilleOffre.verifier(grille, "Excel, Calc, Numbers, Tableau, Metabase, diplôme et anglais");
		var outils = exigences.getFirst();
		assertThat(outils.libelle()).hasSize(120);
		assertThat(outils.termesOffre()).containsExactly("Excel", "Calc", "Numbers", "Tableau");
		assertThat(outils.variantes()).containsExactly("Metabase", "Word", "Writer", "Pages", "PowerPoint", "Keynote");
		assertThat(outils.domaines()).isEmpty();
		assertThat(outils.niveauMin()).isNull();
		assertThat(outils.permis()).isNull();
		assertThat(exigences.get(1).niveauEtudesMin()).isNull();
		assertThat(exigences.get(1).permis()).isNull();
		assertThat(exigences.get(2).niveauMin()).isNull();
	}

	@Test
	void fusionneLesTermesDansLesLimitesSansConfondreGitEtGitHub() {
		var grille = json.readTree("""
				{"exigences":[
				  {"libelle":"Gestion des versions","categorie":"COMPETENCE","importance":"SOUHAITEE",
				   "termesOffre":["Git","Git CLI","Git versioning","Dépôt Git"],"variantes":["Contrôle de versions","Historique"]},
				  {"libelle":"Git","categorie":"OUTIL","importance":"OBLIGATOIRE",
				   "termesOffre":["GIT","Branches","Rebase","Cherry-pick"],"variantes":["Commits","Tags"]},
				  {"libelle":"GitHub","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["GitHub"]},
				  {"libelle":"Linux","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Linux"]}
				]}
				""");
		var exigences = GrilleOffre.verifier(grille,
				"Git, Git CLI, Git versioning, Dépôt Git, Branches, Rebase, Cherry-pick, GitHub et Linux.");
		assertThat(exigences).extracting(GrilleOffre.Exigence::libelle).containsExactly("Git", "GitHub", "Linux");
		var git = exigences.getFirst();
		assertThat(git.categorie()).isEqualTo(RapportAnalyse.Categorie.OUTIL);
		assertThat(git.importance()).isEqualTo(RapportAnalyse.Importance.OBLIGATOIRE);
		assertThat(git.termesOffre()).containsExactly("Git", "Git CLI", "Git versioning", "Dépôt Git");
		assertThat(git.variantes()).containsExactly("Branches", "Rebase", "Cherry-pick", "Contrôle de versions",
				"Historique", "Commits");
	}

	@Test
	void gardeDistinctesLesExigencesDeNiveauDontLesTermesSeRecoupent() {
		var grille = json.readTree("""
				{"exigences":[
				  {"libelle":"Français oral","categorie":"LANGUE","importance":"OBLIGATOIRE",
				   "termesOffre":["français"],"niveauMin":"B2"},
				  {"libelle":"Français écrit","categorie":"LANGUE","importance":"OBLIGATOIRE",
				   "termesOffre":["français écrit"],"niveauMin":"C1"},
				  {"libelle":"Linux","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Linux"]}
				]}
				""");
		var exigences = GrilleOffre.verifier(grille, "Français oral B2, français écrit C1 et Linux.");
		assertThat(exigences).extracting(GrilleOffre.Exigence::libelle)
				.containsExactly("Français oral", "Français écrit", "Linux");
		assertThat(exigences.getFirst().niveauMin()).isEqualTo("B2");
		assertThat(exigences.get(1).niveauMin()).isEqualTo("C1");
	}

	@Test
	void conserveLesQuinzePremieresExigences() {
		var grille = json.createObjectNode();
		var exigences = grille.putArray("exigences");
		for (int i = 1; i <= 16; i++) {
			exigences.addObject().put("libelle", "Expérience " + i).put("categorie", "EXPERIENCE")
					.put("importance", "OBLIGATOIRE").put("anneesMin", i);
		}
		assertThat(GrilleOffre.verifier(grille, "Offre fictive")).hasSize(15)
				.last().satisfies(e -> assertThat(e.anneesMin()).isEqualTo(15));
	}

	@Test
	void lieLesReecrituresAuxExigencesNonProuveesEtVerifieLeTexteExistant() {
		var contenu = json.readTree("""
				{"projets":[{"titre":"Entrepôt","description":"Chargements automatisés avec Airflow"}],
				 "formations":[{"diplome":"Licence informatique"}]}
				""");
		var cv = new Instantane(1L, "CV", "FR", contenu, 1, false);
		var texte = new TexteCv(contenu);
		var evaluation = new EvaluationExigences(contenu, texte, LocalDate.of(2026, 11, 29));
		var grille = List.of(outil("ETL", "OBLIGATOIRE"), outil("Airflow", "SOUHAITEE"));
		var exigences = IntStream.range(0, grille.size()).mapToObj(i -> evaluation.evaluer(i, grille.get(i))).toList();
		var reponse = json.readTree("""
				{"reecritures":[
				  {"chemin":"projets.0.description","avant":"Chargements","apres":"Piloté les chargements","exigences":["ETL"]},
				  {"chemin":"formations.0.diplome","avant":"Licence informatique","apres":"Licence informatique, ETL","exigences":["ETL"]},
				  {"chemin":"projets.0.description","avant":"Chargements automatisés avec Airflow",
				   "apres":"Géré 999","exigences":["ETL"]},
				  {"chemin":"projets.0.description","avant":"Chargements automatisés avec Airflow",
				   "apres":"Chargements automatisés avec Airflow ; précisez l'ETL, si vous l'avez utilisé","exigences":["ETL"]},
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
	void trieLesActionsSansLimiteNiDependreDesConseilsIa() {
		var cv = json.readTree("""
				{"competences":[{"elements":["Canva"]}]}
				""");
		var grille = List.of(outil("Analyse", "SOUHAITEE"), outil("Canva", "OBLIGATOIRE"),
				outil("Excel", "OBLIGATOIRE"), outil("Rédaction", "OBLIGATOIRE"), outil("Autonomie", "SOUHAITEE"),
				outil("Organisation", "SOUHAITEE"), outil("Planification", "SOUHAITEE"), outil("Gestion", "SOUHAITEE"));
		var evaluation = new EvaluationExigences(cv, new TexteCv(cv), LocalDate.of(2026, 11, 29));
		var exigences = IntStream.range(0, grille.size()).mapToObj(i -> evaluation.evaluer(i, grille.get(i))).toList();
		var actions = VerificationAnalyse.calculerActions(exigences, grille);
		assertThat(actions).extracting(Action::exigenceId).containsExactly("e3", "e4", "e2", "e1", "e5", "e6", "e7", "e8");
		assertThat(actions.getFirst().priorite()).isEqualTo(Priorite.HAUTE);
		assertThat(actions.get(2).priorite()).isEqualTo(Priorite.MOYENNE);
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
