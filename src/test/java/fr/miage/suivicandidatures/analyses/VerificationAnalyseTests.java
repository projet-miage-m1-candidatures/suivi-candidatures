package fr.miage.suivicandidatures.analyses;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.MotCle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Priorite;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class VerificationAnalyseTests {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void verifieCitationSourceEtMotEntierSansFaireConfianceALaReponse() {
		TexteCv cv = new TexteCv(json.readTree("""
				{"experiences":[{"poste":"Stagiaire data","entreprise":"Nordlys",
				  "realisations":["J'ai créé des « pipelines SQL » avec PostgreSQL et C++."]}]}
				"""));
		var reponse = json.readTree("""
				{"exigences":[
				  {"libelle":"Pipelines","categorie":"EXPERIENCE","importance":"OBLIGATOIRE","statut":"PROUVEE",
				   "citation":"J’ai CRÉÉ des \\"pipelines   SQL\\"","motsCles":["SQL","sql","C++","greSQL"]},
				  {"libelle":"Spark","categorie":"OUTIL","importance":"SOUHAITEE","statut":"PROUVEE",
				   "citation":"Expert Spark","source":"Formation","motsCles":["Spark"]},
				  {"libelle":"Airflow","categorie":"OUTIL","importance":"SOUHAITEE","statut":"MANQUANTE",
				   "citation":"PostgreSQL","motsCles":[]}
				],"motsCles":[{"terme":"Spark","present":true}]}
				""");

		var resultat = VerificationAnalyse.verifierExigences(reponse, cv, "FR");
		assertThat(resultat.motsCles()).containsExactly(new MotCle("SQL", true), new MotCle("C++", true),
				new MotCle("greSQL", false), new MotCle("Spark", false));
		var parties = resultat.exigences();
		assertThat(parties.get(0).source()).isEqualTo("Stagiaire data · Nordlys");
		assertThat(parties.get(0).motsClesAbsents()).containsExactly("greSQL");
		assertThat(parties.get(1).statut()).isEqualTo(Statut.PARTIELLE);
		assertThat(parties.get(1).citation()).isNull();
		assertThat(parties.get(1).source()).isNull();
		assertThat(parties.get(2).citation()).isNull();
	}

	@Test
	void reutiliseLaVerificationDuCvEtAssocieActionALaReecriture() {
		var contenu = json.readTree("""
				{"projets":[{"titre":"Entrepôt","description":"Chargements automatisés"}]}
				""");
		var cv = new Instantane(1L, "CV", "FR", contenu, 1, false);
		var texte = new TexteCv(contenu);
		var reponse = json.readTree("""
				{"exigences":[
				  {"libelle":"ETL","categorie":"OUTIL","importance":"OBLIGATOIRE","statut":"MANQUANTE"},
				  {"libelle":"Airflow","categorie":"OUTIL","importance":"SOUHAITEE","statut":"MANQUANTE"}
				],"reecritures":[
				  {"chemin":"projets.0.description","avant":"Chargements","apres":"Piloté les chargements"},
				  {"chemin":"projets.0.description","avant":"Chargements automatisés","apres":"Géré 999",
				   "exigences":["ETL"]},
				  {"chemin":"projets.0.description","avant":"Chargements automatisés",
				   "apres":"Piloté les chargements de 999 flux","exigences":["ETL"]}
				],"actions":[
				  {"exigenceId":"e2","titre":"Mettre à jour les compétences","lien":"MODIFIER_CV"},
				  {"exigenceId":"e1","titre":"Réécrire le projet","lien":"REECRITURE"},
				  {"exigenceId":"e2","titre":"Proposition absente","lien":"REECRITURE"},
				  {"exigenceId":"e9","titre":"Identifiant absent","lien":"AJOUTER_PROJET"}
				],"questions":[
				  {"exigenceId":"e1","questions":["A ?","B ?"]},
				  {"exigenceId":"e1","questions":["B ?","C ?","D ?"]},
				  {"exigenceId":"e9","questions":["À retirer ?"]}
				]}
				""");
		var exigences = VerificationAnalyse.verifierExigences(reponse, texte, "FR").exigences();
		var reecritures = VerificationAnalyse.verifierReecritures(reponse, cv, texte);

		assertThat(reecritures).singleElement().satisfies(r -> {
			assertThat(r.section()).isEqualTo("Entrepôt");
			assertThat(r.apres()).isEqualTo("Piloté les chargements de [nombre] flux");
		});
		var actions = VerificationAnalyse.verifierActions(reponse, exigences, reecritures);
		assertThat(actions).hasSize(2);
		assertThat(actions.get(0).exigenceId()).isEqualTo("e1");
		assertThat(actions.get(0).etape()).isEqualTo(3);
		assertThat(actions.get(0).priorite()).isEqualTo(Priorite.HAUTE);
		assertThat(actions.get(1).etape()).isEqualTo(1);
		assertThat(actions.get(1).priorite()).isEqualTo(Priorite.MOYENNE);
		assertThat(VerificationAnalyse.verifierQuestions(reponse, exigences)).singleElement()
				.satisfies(q -> assertThat(q.questions()).isEqualTo(List.of("A ?", "B ?", "C ?")));
	}

	@Test
	void limiteLesExigencesActionsEtReecritures() {
		var contenu = json.readTree("""
				{"profil":"Profil initial"}
				""");
		var cv = new Instantane(1L, "CV", "FR", contenu, 1, false);
		var texte = new TexteCv(contenu);
		var reponse = json.createObjectNode();
		var exigences = reponse.putArray("exigences");
		var actions = reponse.putArray("actions");
		var reecritures = reponse.putArray("reecritures");
		for (int i = 1; i <= 22; i++) {
			exigences.addObject().put("libelle", "Exigence " + i).put("categorie", "AUTRE")
					.put("importance", "SOUHAITEE").put("statut", "MANQUANTE");
			actions.addObject().put("exigenceId", "e" + i).put("titre", "Action " + i).put("lien", "MODIFIER_CV");
			reecritures.addObject().put("chemin", "profil").put("avant", "Profil initial").put("apres", "Un profil plus précis");
		}

		var retenues = VerificationAnalyse.verifierExigences(reponse, texte, "FR").exigences();
		var propositions = VerificationAnalyse.verifierReecritures(reponse, cv, texte);
		assertThat(retenues).hasSize(20);
		assertThat(retenues.getLast().id()).isEqualTo("e20");
		assertThat(propositions).hasSize(6);
		assertThat(VerificationAnalyse.verifierActions(reponse, retenues, propositions)).hasSize(6);
	}
}
