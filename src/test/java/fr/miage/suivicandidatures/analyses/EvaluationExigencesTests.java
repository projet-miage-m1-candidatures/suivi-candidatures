package fr.miage.suivicandidatures.analyses;

import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie.COMPETENCE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie.EXPERIENCE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie.FORMATION;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie.LANGUE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie.OUTIL;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie.SAVOIR_ETRE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.MANQUANTE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.PARTIELLE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.PROUVEE;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

class EvaluationExigencesTests {

	private final JsonMapper json = JsonMapper.builder().build();
	private final LocalDate dateCalcul = LocalDate.of(2026, 11, 29);

	@ParameterizedTest
	@CsvSource({"Java, JavaScript, false", "C++, C++., true", "CI/CD, CI/CD en production, true",
			"C#, C# ici, true", "Node.js, Node.js dans le projet, true", "Power BI, avec Power BI, true",
			"R, Retrait et r, false", "R, avec R, true", "Go, go, false", "Go, Go, true",
			"pipeline, pipelines, true", "pipelines, pipeline, true", "tuyau, tuyaux, true",
			"pipeline modulaire, pipelines modulaires, true", "chargé(e), chargée, true"})
	void trouveLesMotsEntiersAvecLesTolerancesDemandees(String terme, String passage, boolean attendu) {
		assertThat(new RechercheTerme(terme).trouve(passage)).isEqualTo(attendu);
	}

	@Test
	void releveLesPassagesDApprentissageEnFrancaisEtEnAnglais() {
		String enCours = """
				{"experiences":[{"description":"En cours d’apprentissage : dbt, Snowflake. Documenté la migration.",
				  "realisations":["Je me forme à Snowflake.","Basic knowledge of dbt."]}],
				 "competences":[{"groupe":"Data – notions","elements":["dbt","Snowflake"]}]}
				""";
		for (String outil : List.of("dbt", "Snowflake")) {
			var resultat = evaluer(exigence(outil, OUTIL), enCours);
			assertThat(resultat.statut()).isEqualTo(PARTIELLE);
			assertThat(resultat.citations()).hasSize(3);
		}
		assertThat(evaluer(exigence("Snowflake", OUTIL), """
				{"projets":[{"titre":"Migration","description":"En cours d’apprentissage : Snowflake."}]}
				""").statut()).isEqualTo(PARTIELLE);
		assertThat(evaluer(exigence("Snowflake", OUTIL), """
				{"projets":[{"titre":"Migration","description":"Je me forme à dbt. Déployé Snowflake."}]}
				""").statut()).isEqualTo(PROUVEE);
	}

	@ParameterizedTest
	@CsvSource({"Master informatique, 5, PROUVEE", "Master gestion, 5, PARTIELLE",
			"Master informatique, 3, PROUVEE", "Licence informatique, 5, PARTIELLE",
			"BTS informatique, 5, MANQUANTE", "RNCP niveau 7 informatique, 5, PROUVEE",
			"Bac+5 informatique, 5, PROUVEE"})
	void evalueLesDiplomesParNiveauEtParDomaineMemeEnCours(String diplome, int minimum, Statut attendu) {
		var exigence = new GrilleOffre.Exigence("Études", FORMATION, Importance.OBLIGATOIRE,
				List.of("bac+" + minimum), List.of(), null, null, minimum, List.of("informatique"), null);
		assertThat(evaluer(exigence, """
				{"formations":[{"diplome":"%s","enCours":true}]}
				""".formatted(diplome)).statut()).isEqualTo(attendu);
	}

	@ParameterizedTest
	@CsvSource({"DCG (Diplôme de Comptabilité et de Gestion), 3, PROUVEE",
			"DCG (Diplôme de Comptabilité et de Gestion), 5, PARTIELLE",
			"DSCG (Diplôme Supérieur de Comptabilité et de Gestion), 5, PROUVEE"})
	void reconnaitLesDiplomesComptables(String diplome, int minimum, Statut attendu) {
		var exigence = new GrilleOffre.Exigence("Études comptables", FORMATION, Importance.OBLIGATOIRE,
				List.of("bac+" + minimum), List.of(), null, null, minimum, List.of("comptabilité"), null);
		assertThat(evaluer(exigence, """
				{"formations":[{"diplome":"%s"}]}
				""".formatted(diplome)).statut()).isEqualTo(attendu);
	}

	@ParameterizedTest
	@CsvSource({"DCG, PROUVEE", "BTS Tourisme, PARTIELLE", "BTS Comptabilité et gestion, PROUVEE"})
	void unDiplomeDeSpecialiteNommeParLOffreEnALeDomaineMaisPasUnNiveau(String diplome, Statut attendu) {
		var exigence = new GrilleOffre.Exigence("Formation comptable BTS ou DCG", FORMATION, Importance.OBLIGATOIRE,
				List.of("BTS", "DCG"), List.of(), null, null, 2, List.of("comptabilité"), null);
		assertThat(evaluer(exigence, """
				{"formations":[{"diplome":"%s"}]}
				""".formatted(diplome)).statut()).isEqualTo(attendu);
	}

	@Test
	void reconnaitUnPosteAuGenrePresEtIgnoreLeThemeDUnGroupe() {
		var experience = new GrilleOffre.Exigence("2 ans en développement web", EXPERIENCE, Importance.OBLIGATOIRE,
				List.of("développeur web"), List.of(), 2, null, null, List.of(), null);
		assertThat(evaluer(experience, """
				{"experiences":[{"poste":"Développeuse web","debut":"2021-01","fin":"2024-01"}]}
				""").statut()).isEqualTo(PROUVEE);
		assertThat(evaluer(exigence("méthode", SAVOIR_ETRE), """
				{"competences":[{"groupe":"Outils et méthodes","elements":["Excel"]}]}
				""").statut()).isEqualTo(MANQUANTE);
		assertThat(new RechercheTerme("C++").trouve("Langage C")).isFalse();
	}

	@Test
	void trouveUnTermeDansLeContenuDUnPointCleDeFormation() {
		assertThat(evaluer(exigence("machine learning", COMPETENCE), """
				{"formations":[{"diplome":"Master MIAGE","points":[{"theme":"Cours suivis","texte":"Machine learning, SQL"}]}]}
				""").statut()).isEqualTo(PARTIELLE);
	}

	@Test
	void unDiplomeNommeParLOffreAtteintLeNiveauDemande() {
		var exigence = new GrilleOffre.Exigence("DEAES ou CAP AEPE", FORMATION, Importance.OBLIGATOIRE,
				List.of("DEAES", "CAP AEPE"), List.of(), null, null, -1, List.of(), null);
		assertThat(evaluer(exigence, """
				{"formations":[{"diplome":"DEAES (Diplôme d'État d'accompagnant éducatif et social)"}]}
				""").statut()).isEqualTo(PROUVEE);
		assertThat(evaluer(exigence, """
				{"formations":[{"diplome":"Diplôme d'État d'aide-soignant"}]}
				""").statut()).isEqualTo(MANQUANTE);
	}

	@Test
	void uneDureeNEstJamaisUnTermeDExperience() {
		var grille = GrilleOffre.verifier(json.readTree("""
				{"exigences":[
				  {"libelle":"Expérience de 5 ans","categorie":"EXPERIENCE","importance":"OBLIGATOIRE",
				   "termesOffre":["5 An(s)"],"variantes":["5 years"],"anneesMin":5},
				  {"libelle":"Expérience en supply chain","categorie":"EXPERIENCE","importance":"OBLIGATOIRE",
				   "termesOffre":["2 An(s)","supply chain"],"variantes":["2 years of supply chain experience"],"anneesMin":2},
				  {"libelle":"Excel","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Excel"]}
				]}
				"""), "Expérience : 5 An(s). 2 An(s) en supply chain. Excel.");
		assertThat(grille).extracting(GrilleOffre.Exigence::termesOffre)
				.containsExactly(List.of(), List.of("supply chain"), List.of("Excel"));
		assertThat(grille).allSatisfy(e -> assertThat(e.variantes()).isEmpty());
		assertThat(evaluer(grille.getFirst(), """
				{"experiences":[{"poste":"Assistant comptable","debut":"2014-09","fin":"2018-02"},
				  {"poste":"Comptable","debut":"2018-03","enCours":true}]}
				""").statut()).isEqualTo(PROUVEE);
	}

	@Test
	void evalueDiplomeReglementeEtPermisSansMelangerLesRubriques() {
		String cv = """
				{"identite":{"titre":"Ambulancière","permis":["CE"]},
				 "formations":[{"diplome":"Diplôme d’État d’ambulancier"}],
				 "certifications":[{"nom":"Formation en cours : AFGSU"}]}
				""";
		var permis = new GrilleOffre.Exigence("Permis B", FORMATION, Importance.OBLIGATOIRE,
				List.of("permis B"), List.of(), null, null, null, List.of(), "B");
		assertThat(evaluer(permis, cv).statut()).isEqualTo(PROUVEE);
		assertThat(evaluer(exigence("diplôme d'État", FORMATION), cv).statut()).isEqualTo(PARTIELLE);
		assertThat(evaluer(exigence("AFGSU", FORMATION), cv).statut()).isEqualTo(PARTIELLE);
	}

	@ParameterizedTest
	@CsvSource({"B1, B2, PROUVEE", "B1, intermédiaire, PROUVEE", "B2, intermédiaire, PARTIELLE",
			"C1, B1, MANQUANTE", "B2, TOEIC 850, PROUVEE", "C2, Langue maternelle, PROUVEE",
			"C2, IELTS 8.5, PROUVEE", "C1, full professional proficiency, PROUVEE",
			"B2, upper-intermediate, PROUVEE", "B1, '', PARTIELLE"})
	void evalueLesNiveauxDeLangueLibresEtNormalises(String minimum, String niveau, Statut attendu) {
		var exigence = new GrilleOffre.Exigence("English", LANGUE, Importance.OBLIGATOIRE, List.of("English"),
				List.of("anglais"), null, minimum, null, List.of(), null);
		assertThat(evaluer(exigence, """
				{"profil":"Anglais au travail.","langues":[{"langue":"Anglais","niveau":"%s"}]}
				""".formatted(niveau)).statut()).isEqualTo(attendu);
	}

	@Test
	void evalueUneOffreAnglaiseEtUnCvEnFrancaisOuEnAnglais() {
		var grille = GrilleOffre.verifier(json.readTree("""
				{"exigences":[
				  {"libelle":"Gestion de projet","categorie":"COMPETENCE","importance":"OBLIGATOIRE",
				   "termesOffre":["project management"],"variantes":["gestion de projet"]},
				  {"libelle":"Anglais","categorie":"LANGUE","importance":"OBLIGATOIRE","termesOffre":["English"],
				   "variantes":["anglais"],"niveauMin":"B1"},
				  {"libelle":"Autonomie","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["autonomy"],
				   "variantes":["autonomie"]}
				]}
				"""), "Intermediate or advanced English and project management are required. Autonomy is a plus.");
		var francais = evaluer(grille.getFirst(), """
				{"projets":[{"titre":"Collecte","description":"Gestion de projet pour l'association fictive Aulne."}]}
				""");
		var anglais = evaluer(grille.getFirst(), """
				{"experiences":[{"entreprise":"Fictional Alder","description":"Project management for a collection drive."}]}
				""");
		assertThat(francais.statut()).isEqualTo(PROUVEE);
		assertThat(francais.termesAbsents()).containsExactly("project management");
		assertThat(anglais.statut()).isEqualTo(PROUVEE);
		assertThat(anglais.termesAbsents()).isEmpty();
		assertThat(evaluer(grille.get(1), """
				{"langues":[{"langue":"English","niveau":"Advanced"}]}
				""").statut()).isEqualTo(PROUVEE);
		assertThat(evaluer(exigence("autonomie", SAVOIR_ETRE), """
				{"centresInteret":["Organisation de randonnées en autonomie"]}
				""").statut()).isEqualTo(PARTIELLE);
		assertThat(evaluer(exigence("anglais", LANGUE), """
				{"profil":"Je travaille en anglais."}
				""").statut()).isEqualTo(PARTIELLE);
	}

	@Test
	void fusionneLesPeriodesEtCompteLExperienceEnCoursJusquALaDate() {
		var exigence = new GrilleOffre.Exigence("Expérience en logistique", EXPERIENCE, Importance.OBLIGATOIRE,
				List.of("logistique"), List.of(), 1, null, null, List.of(), null);
		assertThat(evaluer(exigence, """
				{"experiences":[
				  {"poste":"Stagiaire logistique","debut":"2026","fin":"2026-07"},
				  {"poste":"Stagiaire logistique","debut":"2026-03","fin":"2026-09"}]}
				""").statut()).isEqualTo(PARTIELLE);
		var prouvee = evaluer(exigence, """
				{"experiences":[{"poste":"Stage en logistique","debut":"2025-11","enCours":true}]}
				""");
		assertThat(prouvee.statut()).isEqualTo(PROUVEE);
		// L'atelier ne propose aucune phrase pour une durée : elle se prouve par les dates des postes.
		assertThat(prouvee.duree()).isTrue();
		var domaine = new GrilleOffre.Exigence("Expérience en logistique", EXPERIENCE, Importance.OBLIGATOIRE,
				List.of("logistique"), List.of(), null, null, null, List.of(), null);
		assertThat(evaluer(domaine, "{\"experiences\":[]}").duree()).isFalse();
		assertThat(evaluer(exigence, """
				{"experiences":[{"poste":"Stage en logistique","debut":"2026-05","enCours":true}]}
				""").statut()).isEqualTo(PARTIELLE);
		assertThat(evaluer(exigence, """
				{"projets":[{"titre":"Logistique","description":"Projet d'un an"}]}
				""").statut()).isEqualTo(MANQUANTE);
		assertThat(evaluer(exigence, """
				{"experiences":[{"poste":"Stage en comptabilité","debut":"2024","fin":"2026"},
				  {"poste":"Mission en logistique","debut":"2026-02","fin":"2026-04"}]}
				""").statut()).isEqualTo(MANQUANTE);
		var dureeSeule = new GrilleOffre.Exigence("Première expérience", EXPERIENCE, Importance.OBLIGATOIRE,
				List.of(), List.of(), 1, null, null, List.of(), null);
		assertThat(evaluer(dureeSeule, """
				{"experiences":[{"poste":"Stage","debut":"2025-11","fin":"2026-11"}]}
				""").statut()).isEqualTo(PROUVEE);
		var metierEnVariante = new GrilleOffre.Exigence("3 ans comme développeur web", EXPERIENCE, Importance.OBLIGATOIRE,
				List.of(), List.of("développeur web", "3 years of experience"), 3, null, null, List.of(), null);
		assertThat(evaluer(metierEnVariante, """
				{"experiences":[{"poste":"Manager de restaurant","debut":"2015-01","fin":"2025-06"},
				  {"poste":"Développeur web (stage)","debut":"2025-09","fin":"2025-12"}]}
				""").statut()).isEqualTo(MANQUANTE);
		var dureeTraduite = new GrilleOffre.Exigence("Au moins 7 ans d'expérience", EXPERIENCE, Importance.OBLIGATOIRE,
				List.of(), List.of("7 years of experience"), 7, null, null, List.of(), null);
		assertThat(evaluer(dureeTraduite, """
				{"experiences":[{"poste":"Assistant comptable","debut":"2014-09","fin":"2018-02"},
				  {"poste":"Comptable","debut":"2018-03","enCours":true}]}
				""").statut()).isEqualTo(PROUVEE);
	}

	private Exigence evaluer(GrilleOffre.Exigence exigence, String contenu) {
		var cv = json.readTree(contenu);
		return new EvaluationExigences(cv, new TexteCv(cv), dateCalcul).evaluer(0, exigence);
	}

	private static GrilleOffre.Exigence exigence(String terme, Categorie categorie) {
		return new GrilleOffre.Exigence(terme, categorie, Importance.OBLIGATOIRE, List.of(terme), List.of(),
				null, null, null, List.of(), null);
	}
}
