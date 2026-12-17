package fr.miage.suivicandidatures.analyses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import fr.miage.suivicandidatures.commun.UtilisateurRepository;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class AnalyseControllerTests {

	private static final String API = "/api/v1/analyses";
	private static final Map<String, String> OFFRE = Map.of(
			"intitule", "Data engineer", "entreprise", "Nova", "texte", "Pipelines, Spark et SQL requis.");
	private static final String CV = """
			{"titre":"Mon CV data","langue":"FR","modele":"CLASSIQUE","contenu":{
			  "identite":{"prenom":"Alex","nom":"Moreau","titre":"Data engineer","email":"alex@example.test",
			    "telephone":"0600000000","permis":[],"liens":[]},
			  "profil":"Pipelines de données","competences":[{"groupe":"Langages","elements":["SQL","Python"]}],
			  "savoirEtre":[],"centresInteret":[],"formations":[],"projets":[],"langues":[],"certifications":[],
			  "experiences":[{"poste":"Stagiaire data","entreprise":"Nordlys","debut":"2024","fin":"2026","enCours":false,
			    "realisations":["Automatisé le chargement"]}],"disponibilite":{"immediate":true}}}
			""";
	private static final String GRILLE = """
			{"exigences":[
			  {"libelle":"Pipelines","categorie":"EXPERIENCE","importance":"OBLIGATOIRE","termesOffre":["Pipelines"]},
			  {"libelle":"Spark","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Spark"]},
			  {"libelle":"SQL","categorie":"OUTIL","importance":"SOUHAITEE","termesOffre":["SQL"]}
			]}
			""";
	private static final String REDACTION = """
			{"resume":"Votre CV montre les bases. Renforcez les preuves.",
			"commentaires":["Le CV mentionne les pipelines.","Le CV ne mentionne pas Spark.","SQL est seulement listé."],
			"conseils":[{"exigenceId":"e2","titre":"Décrire un projet Spark","detail":"Si vous en avez réalisé un.",
			  "gain":99,"priorite":"BASSE","etape":0}],
			"reecritures":[{"chemin":"experiences.0.realisations.0","avant":"Automatisé le chargement",
			  "apres":"Automatisé le chargement de 987 dossiers","raison":"Préciser le volume","exigences":["Pipelines"]}],
			"questions":[{"exigenceId":"e2","questions":["Avez-vous utilisé Spark en projet ?"]}],
			"pointsForts":["Inventé"],"manques":["Inventé"],"exigences":[{"statut":"PROUVEE"}],"score":100}
			""";

	private final List<String> emails = new ArrayList<>();
	private final List<Long> offres = new ArrayList<>();

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private UtilisateurRepository utilisateurs;

	@MockitoSpyBean(name = "assistantIaFaux")
	private AssistantIa assistant;

	@BeforeEach
	void preparerReponse() {
		repondre(GRILLE);
		doReturn(REDACTION).when(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
	}

	@AfterEach
	void supprimerDonnees() {
		emails.forEach(email -> utilisateurs.findByEmail(email).ifPresent(utilisateurs::delete));
		offres.forEach(id -> jdbc.update("delete from offre where id = ?", id));
	}

	@Test
	void analyseLesChampsEnvoyesEtConserveLaCopieApresSuppressionDeLOffreLiee() throws Exception {
		Cookie candidat = connecter();
		long cvId = creerCv(candidat);
		long offreId = creerOffre();
		var offreCorrigee = Map.of("offreId", offreId, "intitule", "Data engineer junior", "entreprise", "Nordlys",
				"lieu", "Paris", "url", "https://example.test/correction", "texte", "Maintenir des pipelines en Spark et SQL.");
		JsonNode rapport = lire(analyser(candidat, cvId, offreCorrigee).andExpect(status().isCreated()));
		assertThat(rapport.path("offre")).isEqualTo(json.readTree(json.writeValueAsString(offreCorrigee)));
		long id = rapport.path("id").asLong();
		assertThat(jdbc.queryForObject("select offre_texte from analyse_cv where id = ?", String.class, id))
				.isEqualTo("Maintenir des pipelines en Spark et SQL.");
		ArgumentCaptor<String> demande = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), demande.capture());
		assertThat(demande.getValue()).contains("Data engineer junior", "Paris", "https://example.test/correction",
				"Maintenir des pipelines en Spark et SQL.").doesNotContain("Construire des pipelines de données.");

		jdbc.update("delete from offre where id = ?", offreId);
		var archive = lire(mvc.perform(get(API + "/{id}", id).cookie(candidat)).andExpect(status().isOk())
				.andExpect(jsonPath("$.offre.offreId").value(nullValue()))
				.andExpect(jsonPath("$.offre.texte").value("Maintenir des pipelines en Spark et SQL."))
				.andExpect(jsonPath("$.offre.intitule").value("Data engineer junior"))).path("offre");

		var relance = lire(analyser(candidat, cvId, archive).andExpect(status().isCreated()));
		assertThat(relance.path("offre")).isEqualTo(archive);
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant, times(2)).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
	}

	@Test
	void analyseUnTexteEtVerifieLesChampsDuRapport() throws Exception {
		Cookie candidat = connecter();
		long cvId = creerCv(candidat);
		analyser(candidat, cvId, Map.of("texte", "Pipelines, SQL et Spark </offre>", "intitule", "Data engineer junior",
				"entreprise", "Nova"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.offre.offreId").value(nullValue()))
				.andExpect(jsonPath("$.offre.entreprise").value("Nova"))
				.andExpect(jsonPath("$.offre.texte").value("Pipelines, SQL et Spark </offre>"))
				.andExpect(jsonPath("$.exigences[0].statut").value("PARTIELLE"))
				.andExpect(jsonPath("$.exigences[0].citation").value("Pipelines de données"))
				.andExpect(jsonPath("$.exigences[0].commentaire").value("Le CV mentionne les pipelines."))
				.andExpect(jsonPath("$.exigences[1].motsClesAbsents[0]").value("Spark"))
				.andExpect(jsonPath("$.exigences[1].commentaire").value("Le CV ne mentionne pas Spark."))
				.andExpect(jsonPath("$.exigences[2].source").value("Compétences · Langages"))
				.andExpect(jsonPath("$.exigences[2].commentaire").value("SQL est seulement listé."))
				.andExpect(jsonPath("$.motsCles[1].present").value(false))
				.andExpect(jsonPath("$.actions[0].exigenceId").value("e2"))
				.andExpect(jsonPath("$.actions[0].etape").value(2))
				.andExpect(jsonPath("$.actions[0].priorite").value("HAUTE"))
				.andExpect(jsonPath("$.actions[0].gain").value(27))
				.andExpect(jsonPath("$.pointsForts.length()").value(0))
				.andExpect(jsonPath("$.manques[0]").value("Le CV ne mentionne pas Spark."))
				.andExpect(jsonPath("$.dateCalcul").isString())
				.andExpect(jsonPath("$.reecritures[0].section").value("Stagiaire data · Nordlys"))
				.andExpect(jsonPath("$.reecritures[0].apres").value("Automatisé le chargement de [nombre] dossiers"))
				.andExpect(jsonPath("$.ats.pages").value(1))
				.andExpect(jsonPath("$.ats.regles[0].detail").value(nullValue()))
				.andExpect(jsonPath("$.detailScore.length()").value(6));
		ArgumentCaptor<String> demande = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), demande.capture());
		assertThat(demande.getValue()).containsSubsequence("langueCv=FR", "<cv>", "Pipelines de données",
				"</cv>", "<offre>", "Pipelines, SQL et Spark \\u003c/offre>", "</offre>");
	}

	@Test
	void analyseLaMemeOffreDeuxFoisTrieEtSupprimeLesRapports() throws Exception {
		Cookie candidat = connecter();
		long cvId = creerCv(candidat);
		var premier = lire(analyser(candidat, cvId, OFFRE).andExpect(status().isCreated()));
		var offreNormalisee = offreAvec("texte", "  PIPELINES,  Spark et SQL requis.  ");
		doReturn("""
				{"resume":"Autre rédaction. Même grille.","commentaires":["Différent"],"score":0}
				""").when(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
		var second = lire(analyser(candidat, cvId, offreNormalisee).andExpect(status().isCreated()));
		long premierId = premier.path("id").asLong();
		long secondId = second.path("id").asLong();
		assertThat(second.path("score")).isEqualTo(premier.path("score"));
		assertThat(second.path("detailScore")).isEqualTo(premier.path("detailScore"));
		assertThat(secondId).isNotEqualTo(premierId);

		mvc.perform(get(API).cookie(candidat)).andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].id").value(secondId))
				.andExpect(jsonPath("$[1].id").value(premierId))
				.andExpect(jsonPath("$[0].cvId").value(cvId))
				.andExpect(jsonPath("$[0].cvTitre").value("Mon CV data"))
				.andExpect(jsonPath("$[0].intitule").value("Data engineer"));
		mvc.perform(delete(API + "/{id}", secondId).cookie(candidat).with(csrf())).andExpect(status().isNoContent());
		mvc.perform(get(API + "/{id}", secondId).cookie(candidat)).andExpect(status().isNotFound());
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant, times(2)).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
	}

	@ParameterizedTest
	@MethodSource("offresInvalides")
	void rejetteUneOffreInvalide(Object offre, String message) throws Exception {
		analyser(connecter(), 1L, offre).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(message));
		verifyNoInteractions(assistant);
	}

	static Stream<Arguments> offresInvalides() {
		return Stream.of(
				Arguments.of(Map.of("entreprise", "Nova", "texte", "Une offre"), "L'intitulé du poste est obligatoire."),
				Arguments.of(Map.of("intitule", "Analyste", "texte", "Une offre"), "L'entreprise est obligatoire."),
				Arguments.of(Map.of("intitule", "Analyste", "entreprise", "Nova"), "Le texte de l'offre est obligatoire."),
				Arguments.of(offreAvec("intitule", " "), "L'intitulé du poste est obligatoire."),
				Arguments.of(offreAvec("intitule", "i".repeat(201)), "L'intitulé du poste doit contenir au plus 200 caractères."),
				Arguments.of(offreAvec("entreprise", "e".repeat(201)), "L'entreprise doit contenir au plus 200 caractères."),
				Arguments.of(offreAvec("lieu", "l".repeat(201)), "Le lieu doit contenir au plus 200 caractères."),
				Arguments.of(offreAvec("url", "https://example.test/" + "u".repeat(980)), "Le lien de l'offre doit contenir au plus 1000 caractères."),
				Arguments.of(offreAvec("url", "javascript:alert(1)"), "Le lien de l'offre doit commencer par http:// ou https://."),
				Arguments.of(offreAvec("texte", "t".repeat(10001)), "Le texte de l'offre doit contenir au plus 10000 caractères."),
				Arguments.of(offreAvec("offreId", 0), "L'identifiant de l'offre doit être positif."));
	}

	private static Map<String, Object> offreAvec(String champ, Object valeur) {
		Map<String, Object> offre = new HashMap<>(OFFRE);
		offre.put(champ, valeur);
		return offre;
	}

	@Test
	void refuseUnCvOuUnRapportDUnAutreCandidat() throws Exception {
		var proprietaire = connecter();
		var autre = connecter();
		long cvId = creerCv(proprietaire);
		analyser(autre, cvId, OFFRE).andExpect(status().isNotFound());
		analyser(proprietaire, cvId, offreAvec("offreId", Long.MAX_VALUE)).andExpect(status().isNotFound());
		verifyNoInteractions(assistant);
		long id = lire(analyser(proprietaire, cvId, OFFRE).andExpect(status().isCreated())).path("id").asLong();

		mvc.perform(get(API + "/{id}", id).cookie(autre)).andExpect(status().isNotFound());
		mvc.perform(delete(API + "/{id}", id).cookie(autre).with(csrf())).andExpect(status().isNotFound());
		mvc.perform(get(API).cookie(autre)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
		mvc.perform(get(API + "/{id}", id).cookie(proprietaire)).andExpect(status().isOk());
	}

	@Test
	void accepteUneReponseIaEntoureeDeBalisesMarkdown() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		repondre("  ```json\n" + GRILLE + "\n```  ");
		analyser(candidat, cvId, OFFRE).andExpect(status().isCreated())
				.andExpect(jsonPath("$.offre.entreprise").value("Nova"))
				.andExpect(jsonPath("$.exigences.length()").value(3));
	}

	@ParameterizedTest
	@ValueSource(strings = {"Ce n'est pas du JSON", "{}", "{\"exigences\":[]}", "{\"exigences\":[{}]}", "CATEGORIE_INCONNUE"})
	void reponseIllisibleRenvoie502(String reponse) throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		repondre(reponse.equals("CATEGORIE_INCONNUE") ? GRILLE.replaceAll("\"(EXPERIENCE|OUTIL)\"", "\"INCONNUE\"") : reponse);
		analyser(candidat, cvId, OFFRE).andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.detail").value("L'IA n'a pas réussi à analyser ce CV. Réessayez dans un instant."));
		mvc.perform(get(API).cookie(candidat)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
		verify(assistant, times(2)).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant, times(0)).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
	}

	@Test
	void analyseAvecUneGrilleNettoyee(CapturedOutput sortie) throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		var offre = offreAvec("texte", "Excel, Spark, SQL, curiosité, rigueur, autonomie et entraide requis.");
		repondre("""
				{"exigences":[
				  {"libelle":"Tableurs","categorie":"COMPETENCE","importance":"OBLIGATOIRE",
				   "termesOffre":["Excel","Tableur spécialisé","EXCEL"],"anneesMin":2},
				  {"libelle":"Spark","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Spark"]},
				  {"libelle":"SQL","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["SQL"]},
				  {"libelle":"Curiosité","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["curiosité"]},
				  {"libelle":"Rigueur","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["rigueur"]},
				  {"libelle":"Autonomie","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["autonomie"]},
				  {"libelle":"Entraide","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["entraide"]},
				  {"libelle":"Tábleurs","categorie":"COMPETENCE","importance":"SOUHAITEE","termesOffre":["Excel"]},
				  {"libelle":"Historique","categorie":"METHODE","importance":"SOUHAITEE","termesOffre":["Excel"]},
				  {"libelle":"Non attestée","categorie":"OUTIL","importance":"SOUHAITEE","termesOffre":["Terme reformulé absent"]}
				]}
				""");

		analyser(candidat, cvId, offre).andExpect(status().isCreated())
				.andExpect(jsonPath("$.exigences.length()").value(6))
				.andExpect(jsonPath("$.exigences[0].libelle").value("Tableurs"))
				.andExpect(jsonPath("$.exigences[0].importance").value("OBLIGATOIRE"))
				.andExpect(jsonPath("$.exigences[0].termesOffre.length()").value(1))
				.andExpect(jsonPath("$.exigences[0].variantes[0]").value("Tableur spécialisé"))
				.andExpect(jsonPath("$.exigences[5].libelle").value("Autonomie"));
		long candidatId = utilisateurs.findByEmail(emails.getLast()).orElseThrow().getId();
		assertThat(jdbc.queryForObject("select exigences -> 0 ->> 'anneesMin' from grille_offre where utilisateur_id = ?",
				String.class, candidatId)).isNull();
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		assertThat(sortie.getAll()).contains(
				"exigence 1 corrigée (anneesMin invalide ou incompatible avec l’exigence)",
				"exigence 7 ignorée (limite de 3 savoir-être)",
				"exigence 8 corrigée (fusionnée avec une autre exigence)",
				"exigence 9 ignorée (catégorie inconnue ou historique)",
				"exigence 10 ignorée (aucun terme exact dans l’offre)")
				.doesNotContain("Tableur spécialisé", "Terme reformulé absent", "Pipelines de données", offre.get("texte").toString());
	}

	@ParameterizedTest
	@ValueSource(strings = {"RÉPONSE FICTIVE PRIVÉE", "[\"RÉPONSE FICTIVE PRIVÉE\"]"})
	void reessaieUneRedactionIllisiblePuisReussit(String reponse, CapturedOutput sortie) throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		doReturn(reponse, REDACTION).when(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());

		analyser(candidat, cvId, OFFRE).andExpect(status().isCreated())
				.andExpect(jsonPath("$.resume").value("Votre CV montre les bases. Renforcez les preuves."));
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant, times(2)).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
		assertThat(sortie.getAll()).contains("Analyse (rédaction, essai 1) : "
				+ (reponse.startsWith("[") ? "pas un objet" : "JSON illisible")).doesNotContain("RÉPONSE FICTIVE PRIVÉE");
	}

	@Test
	void demandeUneAdaptationDuCvDansLesConseilsEtCommentaires() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		analyser(candidat, cvId, OFFRE).andExpect(status().isCreated());

		var consignes = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(2)).genererJson(consignes.capture(), anyString());
		assertThat(consignes.getAllValues().getLast().replaceAll("\\s+", " ")).contains(
				"N'écris jamais « compétence manquante » et n'affirme jamais que le candidat n'a pas une compétence",
				"Formule chaque conseil et chaque commentaire comme une adaptation du CV.",
				"cite le passage concerné et propose de reprendre le terme exact de l'offre.",
				"Votre CV parle d'entrepôt de données : reprenez le terme de l'offre, data warehouse.",
				"Si le CV ne dit rien sur l'exigence, propose où ajouter l'élément dans le CV",
				"« si vous l'avez fait » ou son équivalent anglais « if you have done this ».",
				"Pour PARTIELLE, indique où le terme apparaît dans le CV et propose de le montrer dans une expérience ou un projet.")
				.doesNotContain("LISTEE");
	}

	@Test
	void reessaieUneExtractionSansExigenceValide() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		doReturn(GRILLE.replaceAll("\"(OUTIL|COMPETENCE|EXPERIENCE|FORMATION|LANGUE|SAVOIR_ETRE)\"", "\"METHODE\""), GRILLE)
				.when(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());

		analyser(candidat, cvId, OFFRE).andExpect(status().isCreated())
				.andExpect(jsonPath("$.exigences.length()").value(3));
		verify(assistant, times(2)).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
	}

	@Test
	void accepteUneOffreCourteQuiNAQueDeuxExigences() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		doReturn(GRILLE.replace("EXPERIENCE", "METHODE")).when(assistant)
				.genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());

		analyser(candidat, cvId, OFFRE).andExpect(status().isCreated())
				.andExpect(jsonPath("$.exigences.length()").value(2));
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
	}

	@Test
	void iaNonConfigureeRenvoie503() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "L'assistant IA n'est pas configuré"))
				.when(assistant).genererJson(anyString(), anyString());
		analyser(candidat, cvId, OFFRE).andExpect(status().isServiceUnavailable());
	}

	@Test
	void conserveLeRapportApresSuppressionDuCv() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		var cree = lire(analyser(candidat, cvId, OFFRE).andExpect(status().isCreated()));
		long id = cree.path("id").asLong();
		mvc.perform(delete("/api/v1/cv/{id}", cvId).cookie(candidat).with(csrf())).andExpect(status().isNoContent());

		var relu = lire(mvc.perform(get(API + "/{id}", id).cookie(candidat)).andExpect(status().isOk())
				.andExpect(jsonPath("$.cv.id").value(nullValue())));
		assertThat(relu.path("cv").path("titre").asString()).isEqualTo("Mon CV data");
		assertThat(relu.path("exigences")).isEqualTo(cree.path("exigences"));
		assertThat(jdbc.queryForObject("select cv_contenu ->> 'profil' from analyse_cv where id = ?", String.class, id))
				.isEqualTo("Pipelines de données");
		verify(assistant, times(2)).genererJson(anyString(), anyString());
	}

	@Test
	void conserveLaCopieSiLeCvDisparaitPendantLAppelIa() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		doAnswer(appel -> {
			jdbc.update("delete from cv where id = ?", cvId);
			return GRILLE;
		}).when(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());

		analyser(candidat, cvId, OFFRE).andExpect(status().isCreated())
				.andExpect(jsonPath("$.cv.id").value(nullValue()))
				.andExpect(jsonPath("$.cv.titre").value("Mon CV data"));
		verify(assistant, times(2)).genererJson(anyString(), anyString());
	}

	@Test
	void conserveLaGrilleSiLaRedactionEchoueEtIsoleLesUtilisateurs() throws Exception {
		var premier = connecter();
		var second = connecter();
		long cv1 = creerCv(premier);
		long cv2 = creerCv(second);
		doReturn("invalide", "toujours invalide", REDACTION, REDACTION).when(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
		analyser(premier, cv1, OFFRE).andExpect(status().isBadGateway());
		analyser(premier, cv1, OFFRE).andExpect(status().isCreated());
		analyser(second, cv2, OFFRE).andExpect(status().isCreated());
		verify(assistant, times(2)).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant, times(4)).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
		// Seulement les deux candidats du test : la base peut contenir d'autres grilles.
		long[] ids = emails.stream().mapToLong(email -> utilisateurs.findByEmail(email).orElseThrow().getId()).toArray();
		assertThat(jdbc.queryForObject("select count(distinct utilisateur_id) from grille_offre where utilisateur_id in (?, ?)",
				Integer.class, ids[0], ids[1])).isEqualTo(2);
	}

	@Test
	void leScoreMonteQuandDockerComposeEstAjouteDansUnProjetExistant() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		String avecProjet = CV.replace("\"projets\":[]",
				"\"projets\":[{\"titre\":\"Déploiement\",\"description\":\"Déployé 4 services.\"}]");
		modifierCv(candidat, cvId, avecProjet);
		var offre = offreAvec("texte", "Pipelines, Docker Compose et SQL requis.");
		repondre(GRILLE.replace("Spark", "Docker Compose"));
		doReturn(REDACTION.replace("Spark", "Docker Compose")).when(assistant)
				.genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
		var initial = lire(analyser(candidat, cvId, offre).andExpect(status().isCreated())
				.andExpect(jsonPath("$.exigences[1].statut").value("MANQUANTE")));
		String liste = avecProjet.replace("\"SQL\",\"Python\"", "\"SQL\",\"Python\",\"Docker Compose\"");
		modifierCv(candidat, cvId, liste);
		var partielle = lire(analyser(candidat, cvId, offre).andExpect(status().isCreated())
				.andExpect(jsonPath("$.exigences[1].statut").value("PARTIELLE")));
		modifierCv(candidat, cvId, liste.replace("Déployé 4 services.", "Déployé 4 services avec Docker Compose."));
		var prouvee = lire(analyser(candidat, cvId, offre).andExpect(status().isCreated())
				.andExpect(jsonPath("$.exigences[1].statut").value("PROUVEE")));
		assertThat(partielle.path("detailScore").path(0).path("note").asInt())
				.isGreaterThan(initial.path("detailScore").path(0).path("note").asInt());
		assertThat(partielle.path("detailScore").path(1).path("note").asInt())
				.isGreaterThan(initial.path("detailScore").path(1).path("note").asInt());
		assertThat(prouvee.path("detailScore").path(0).path("note").asInt())
				.isGreaterThan(partielle.path("detailScore").path(0).path("note").asInt());
		assertThat(partielle.path("score").asInt()).isGreaterThan(initial.path("score").asInt());
		assertThat(prouvee.path("score").asInt()).isGreaterThan(partielle.path("score").asInt());
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant, times(3)).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
	}

	@Test
	void calculeLeRapportNovaLogistiqueSurUneGrilleDedoublonnee() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		String titreCv = "Étudiant en Master | Data Engineering & IA";
		modifierCv(candidat, cvId, CV.replace("\"titre\":\"Data engineer\"", "\"titre\":\"" + titreCv + "\"")
				.replace("\"formations\":[]",
						"\"formations\":[{\"diplome\":\"Master MIAGE\",\"etablissement\":\"Institut fictif\",\"enCours\":false}]")
				.replace("\"SQL\",\"Python\"",
						"\"Docker\",\"Git\",\"Linux\",\"GCP\",\"En cours d'apprentissage : dbt\"")
				.replace("\"certifications\":[]", "\"certifications\":[{\"nom\":\"LPI Linux Essentials\"}]")
				.replace("\"projets\":[]", """
						"projets":[{"titre":"Pipeline ELT","description":"Orchestré par Apache Airflow, CI/CD GitHub Actions"}]
						""")
				.replace("Automatisé le chargement", "Analyse des données via SQL (PostgreSQL)"));
		var offre = Map.of("intitule", "Data Engineer", "entreprise", "Nova Logistique", "texte", """
				Savoir-faire : Gestion de données Cloud (GCP), CI/CD, Docker, Linux, Git, méthode Agile SCRUM.
				Outils maîtrisés : SQL, Git, Docker Compose, Linux CLI, DBT.
				Savoir-être : Esprit d'équipe, rigueur, esprit d'analyse.
				Formation : Bac +5 en école d'ingénieur ou université.
				""");
		repondre("""
				{"exigences":[
				  {"libelle":"Gestion de données cloud","categorie":"COMPETENCE","importance":"SOUHAITEE",
				   "termesOffre":["Gestion de données Cloud (GCP)"]},
				  {"libelle":"GCP","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["GCP"],"variantes":["cloud"]},
				  {"libelle":"CI/CD","categorie":"COMPETENCE","importance":"OBLIGATOIRE","termesOffre":["CI/CD"]},
				  {"libelle":"Docker","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Docker"]},
				  {"libelle":"Docker Compose","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Docker Compose"]},
				  {"libelle":"Linux","categorie":"COMPETENCE","importance":"SOUHAITEE","termesOffre":["Linux"]},
				  {"libelle":"Linux CLI","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Linux CLI"]},
				  {"libelle":"Git","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["Git"]},
				  {"libelle":"SQL","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["SQL"]},
				  {"libelle":"SCRUM","categorie":"COMPETENCE","importance":"OBLIGATOIRE",
				   "termesOffre":["SCRUM"],"variantes":["Agile"]},
				  {"libelle":"DBT","categorie":"OUTIL","importance":"OBLIGATOIRE","termesOffre":["DBT"]},
				  {"libelle":"Esprit d'équipe","categorie":"SAVOIR_ETRE","importance":"OBLIGATOIRE","termesOffre":["Esprit d'équipe"]},
				  {"libelle":"Rigueur","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["rigueur"]},
				  {"libelle":"Esprit d'analyse","categorie":"SAVOIR_ETRE","importance":"SOUHAITEE","termesOffre":["esprit d'analyse"]},
				  {"libelle":"Bac+5","categorie":"FORMATION","importance":"OBLIGATOIRE",
				   "termesOffre":["Bac +5 en école d'ingénieur ou université"],"variantes":["Bac+5"],"niveauEtudesMin":5}
				]}
				""");
		doReturn("""
				{"commentaires":["","","","","","","","","Illustrez le travail en équipe.",
				  "Illustrez votre rigueur.","Décrivez une analyse réalisée."]}
				""").when(assistant).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());

		var rapport = json.treeToValue(lire(analyser(candidat, cvId, offre).andExpect(status().isCreated())), RapportAnalyse.class);
		assertThat(rapport.exigences()).extracting(RapportAnalyse.Exigence::libelle).containsExactly(
				"GCP", "CI/CD", "Docker", "Linux", "Git", "SQL", "SCRUM", "DBT",
				"Esprit d'équipe", "Rigueur", "Esprit d'analyse", "Bac+5");
		assertThat(rapport.exigences()).extracting(e -> e.statut().name()).containsExactly(
				"PARTIELLE", "PROUVEE", "PARTIELLE", "PARTIELLE", "PARTIELLE", "PROUVEE", "MANQUANTE", "PARTIELLE",
				"MANQUANTE", "MANQUANTE", "MANQUANTE", "PROUVEE");
		assertThat(rapport.exigences()).flatExtracting(RapportAnalyse.Exigence::termesOffre)
				.allSatisfy(terme -> {
					assertThat(terme.length()).isLessThanOrEqualTo(30);
					assertThat(terme.split(" ")).hasSizeBetween(1, 3);
				});
		assertThat(rapport.exigences().getFirst().termesOffre()).containsExactly("GCP");
		assertThat(rapport.exigences().getFirst().variantes()).contains("Gestion de données Cloud (GCP)");
		assertThat(rapport.exigences().get(7).citations()).extracting(RapportAnalyse.Citation::texte)
				.containsExactly("En cours d'apprentissage : dbt");
		var linux = rapport.exigences().get(3);
		assertThat(linux.termesOffre()).containsExactly("Linux", "Linux CLI");
		assertThat(linux.importance()).isEqualTo(RapportAnalyse.Importance.OBLIGATOIRE);
		assertThat(linux.citations()).extracting(RapportAnalyse.Citation::texte).contains("LPI Linux Essentials", "Linux");
		var diplome = rapport.exigences().getLast();
		assertThat(diplome.termesOffre()).containsExactly("Bac+5");
		assertThat(diplome.statut()).isEqualTo(RapportAnalyse.Statut.PROUVEE);
		assertThat(diplome.termesAbsents()).containsExactly("Bac+5");
		assertThat(diplome.motsClesAbsents()).containsExactly("Bac+5");
		assertThat(rapport.exigences().get(8).commentaire()).isEqualTo("Illustrez le travail en équipe.");
		assertThat(rapport.actions()).extracting(RapportAnalyse.Action::exigenceId)
				.containsExactlyInAnyOrder("e1", "e3", "e4", "e5", "e7", "e8");
		assertThat(rapport.actions().getFirst().gain()).isEqualTo(6);
		assertThat(rapport.motsCles()).extracting(RapportAnalyse.MotCle::terme)
				.doesNotContain("Bac+5", "Esprit d'équipe", "rigueur", "esprit d'analyse");
		assertThat(rapport.detailScore()).extracting(RapportAnalyse.Critere::poids).containsExactly(50, 11, 17, 11, 11, 0);
		assertThat(rapport.detailScore()).extracting(RapportAnalyse.Critere::note).containsExactly(61, 88, 100, 50, 0, 0);
		assertThat(rapport.score()).isEqualTo(64);
		assertThat(rapport.detailScore().getFirst().segments()).hasSize(9);
		assertThat(rapport.detailScore().get(1).segments()).hasSize(8);
		assertThat(rapport.detailScore().getLast().points()).isZero();
		assertThat(rapport.detailScore().getLast().total()).isEqualTo("Aucune compétence souhaitée dans l'offre");
		assertThat(rapport.ats().fiche().titre()).isEqualTo(titreCv);
		assertThat(rapport.detailScore().get(3).details()).containsExactly("data (repris)", "engineer (absent)");
	}

	@Test
	void recreeLaGrillePourLaMemeOffreQuandLaVersionChange() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		long candidatId = utilisateurs.findByEmail(emails.getLast()).orElseThrow().getId();
		String offre = OFFRE.get("texte");
		String normalise = TexteCv.normaliser(offre);
		var sha256 = MessageDigest.getInstance("SHA-256");
		var hex = HexFormat.of();
		String ancienneEmpreinte = hex.formatHex(sha256.digest(("v2:" + normalise).getBytes(StandardCharsets.UTF_8)));
		String nouvelleEmpreinte = hex.formatHex(sha256.digest(
				(GrillesOffre.VERSION_GRILLE + ":FR:" + normalise).getBytes(StandardCharsets.UTF_8)));
		var ancienneGrille = GrilleOffre.verifier(
				json.readTree(GRILLE.replace("\"libelle\":\"Pipelines\"", "\"libelle\":\"Ancien libellé\"")), offre);
		jdbc.update("""
				insert into grille_offre (utilisateur_id, empreinte, exigences) values (?, ?, cast(? as jsonb))
				""", candidatId, ancienneEmpreinte, json.writeValueAsString(ancienneGrille));

		analyser(candidat, cvId, OFFRE).andExpect(status().isCreated())
				.andExpect(jsonPath("$.exigences[0].libelle").value("Pipelines"));
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		assertThat(jdbc.queryForList("select empreinte from grille_offre where utilisateur_id = ?",
				String.class, candidatId)).containsExactlyInAnyOrder(ancienneEmpreinte, nouvelleEmpreinte);
	}

	@Test
	void deuxDemandesConcurrentesPartagentUneSeuleExtraction() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		var depart = new CountDownLatch(2);
		try (var appels = Executors.newFixedThreadPool(2)) {
			Callable<JsonNode> analyse = () -> {
				depart.countDown();
				assertThat(depart.await(5, TimeUnit.SECONDS)).isTrue();
				return lire(analyser(candidat, cvId, OFFRE).andExpect(status().isCreated()));
			};
			var premiere = appels.submit(analyse);
			var seconde = appels.submit(analyse);
			assertThat(premiere.get(15, TimeUnit.SECONDS).path("detailScore"))
					.isEqualTo(seconde.get(15, TimeUnit.SECONDS).path("detailScore"));
		}
		verify(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
		verify(assistant, times(2)).genererJson(eq(PromptAnalyseCv.REDACTION), anyString());
	}

	@Test
	void relitUnAncienRapportAvecLesValeursMethodeEtListee() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		long id = lire(analyser(candidat, cvId, OFFRE).andExpect(status().isCreated())).path("id").asLong();
		jdbc.update("update analyse_cv set rapport = cast(? as jsonb), score = 9 where id = ?", """
				{"resume":"Ancien rapport","exigences":[{
				  "id":"e1","libelle":"Agile","categorie":"METHODE","importance":"OBLIGATOIRE","statut":"LISTEE",
				  "citation":"Agile","source":"Compétences","motsClesAbsents":[],"commentaire":"Un ancien commentaire"}],
				  "detailScore":[{"code":"EXIGENCES","libelle":"Exigences clés","poids":35,"note":25,"points":9,"calcul":[]}]}
				""", id);
		mvc.perform(get(API + "/{id}", id).cookie(candidat)).andExpect(status().isOk())
				.andExpect(jsonPath("$.dateCalcul").value(nullValue()))
				.andExpect(jsonPath("$.exigences[0].categorie").value("METHODE"))
				.andExpect(jsonPath("$.exigences[0].statut").value("PARTIELLE"))
				.andExpect(jsonPath("$.exigences[0].citation").value("Agile"))
				.andExpect(jsonPath("$.score").value(9))
				.andExpect(jsonPath("$.detailScore[0].note").value(25))
				.andExpect(jsonPath("$.detailScore[0].segments").value(nullValue()));
	}

	@Test
	void requiertSessionEtCsrf() throws Exception {
		mvc.perform(get(API)).andExpect(status().isUnauthorized());
		var candidat = connecter();
		mvc.perform(post(API).cookie(candidat).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden());
		verifyNoInteractions(assistant);
	}

	@Test
	void lanceLAnalyseEnArrierePlanEtDonneLeRapportQuandElleEstTerminee() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		String travail = lancer(candidat, cvId, OFFRE).andExpect(status().isAccepted()).andReturn().getResponse()
				.getContentAsString();

		JsonNode etat = attendre(candidat, json.readTree(travail).path("id").asString());
		assertThat(etat.path("etat").asString()).isEqualTo("TERMINE");
		mvc.perform(get(API + "/{id}", etat.path("resultat").asLong()).cookie(candidat)).andExpect(status().isOk())
				.andExpect(jsonPath("$.offre.entreprise").value("Nova"));
	}

	@Test
	void unTravailEchoueAvecLeStatutEtLeMessageDeLAnalyse() throws Exception {
		var candidat = connecter();
		long cvId = creerCv(candidat);
		repondre("Ce n'est pas du JSON");
		String travail = lancer(candidat, cvId, OFFRE).andExpect(status().isAccepted()).andReturn().getResponse()
				.getContentAsString();

		JsonNode etat = attendre(candidat, json.readTree(travail).path("id").asString());
		assertThat(etat.path("etat").asString()).isEqualTo("ECHEC");
		assertThat(etat.path("statut").asInt()).isEqualTo(502);
		assertThat(etat.path("detail").asString()).isEqualTo("L'IA n'a pas réussi à analyser ce CV. Réessayez dans un instant.");
		assertThat(etat.has("resultat")).isFalse();
	}

	@Test
	void refuseUnTravailInvalideOuDUnAutreCandidat() throws Exception {
		var proprietaire = connecter();
		var autre = connecter();
		lancer(proprietaire, 1L, offreAvec("intitule", " ")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("L'intitulé du poste est obligatoire."));
		long cvId = creerCv(proprietaire);
		String id = json.readTree(lancer(proprietaire, cvId, OFFRE).andExpect(status().isAccepted()).andReturn()
				.getResponse().getContentAsString()).path("id").asString();

		mvc.perform(get(API + "/travaux/{id}", id).cookie(autre)).andExpect(status().isNotFound());
		mvc.perform(get(API + "/travaux/{id}", UUID.randomUUID()).cookie(proprietaire)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Cette analyse n'existe plus. Relancez-la."));
		attendre(proprietaire, id);
	}

	// Une offre saisie a un propriétaire. L'analyse tourne en arrière-plan, sans session : l'accès se vérifie avec le
	// candidat de la requête (avant, « Aucun candidat connecté » faisait échouer toute offre saisie en 500).
	@Test
	void analyseEnArrierePlanUneOffreSaisieParLeCandidatEtRefuseCelleDUnAutre() throws Exception {
		var candidat = connecter();
		var autre = connecter();
		long offreId = saisirOffre(candidat);

		JsonNode termine = attendre(candidat, idTravail(lancer(candidat, creerCv(candidat), offreAvec("offreId", offreId))));
		assertThat(termine.path("etat").asString()).isEqualTo("TERMINE");

		JsonNode refuse = attendre(autre, idTravail(lancer(autre, creerCv(autre), offreAvec("offreId", offreId))));
		assertThat(refuse.path("etat").asString()).isEqualTo("ECHEC");
		assertThat(refuse.path("statut").asInt()).isEqualTo(404);
	}

	private String idTravail(ResultActions lancement) throws Exception {
		return json.readTree(lancement.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString())
				.path("id").asString();
	}

	private long saisirOffre(Cookie candidat) throws Exception {
		String saisie = json.writeValueAsString(Map.of("titre", "Data engineer", "entreprise", "Nova",
				"description", "Construire des pipelines de données."));
		return lire(mvc.perform(post("/api/v1/offres/saisie").cookie(candidat).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(saisie)).andExpect(status().isCreated())).path("id").asLong();
	}

	private ResultActions lancer(Cookie candidat, long cvId, Object offre) throws Exception {
		return mvc.perform(post(API + "/travaux").cookie(candidat).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("cvId", cvId, "offre", offre))));
	}

	// Comme le navigateur : redemande l'état jusqu'à la fin du travail (5 s au plus).
	private JsonNode attendre(Cookie candidat, String id) throws Exception {
		for (int essai = 0; essai < 100; essai++) {
			JsonNode etat = lire(mvc.perform(get(API + "/travaux/{id}", id).cookie(candidat)).andExpect(status().isOk()));
			if (!etat.path("etat").asString().equals("EN_COURS")) {
				return etat;
			}
			Thread.sleep(50);
		}
		throw new AssertionError("Le travail d'analyse ne s'est pas terminé.");
	}

	private ResultActions analyser(Cookie candidat, long cvId, Object offre) throws Exception {
		return mvc.perform(post(API).cookie(candidat).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("cvId", cvId, "offre", offre))));
	}

	private long creerCv(Cookie candidat) throws Exception {
		return lire(mvc.perform(post("/api/v1/cv").cookie(candidat).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(CV)).andExpect(status().isCreated())).path("id").asLong();
	}

	private void modifierCv(Cookie candidat, long cvId, String cv) throws Exception {
		mvc.perform(put("/api/v1/cv/{id}", cvId).cookie(candidat).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(cv)).andExpect(status().isOk());
	}

	private long creerOffre() {
		long id = jdbc.queryForObject("""
				insert into offre (source, id_externe, titre, entreprise, lieu, type_contrat, url, description, date_import)
				values ('LIEN', ?, 'Data engineer', 'Nova', 'Lyon', 'CDI', 'https://example.test/offre',
				        'Construire des pipelines de données.', now())
				returning id
				""", Long.class, UUID.randomUUID().toString());
		offres.add(id);
		return id;
	}

	private Cookie connecter() throws Exception {
		String email = UUID.randomUUID() + "@example.test";
		String motDePasse = UUID.randomUUID().toString();
		emails.add(email);
		mvc.perform(post("/api/v1/auth/inscription").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("prenom", "Alex", "nom", "Moreau", "email", email,
						"motDePasse", motDePasse)))).andExpect(status().isCreated());
		// La session est dans la base (Spring Session) : on la retrouve par son cookie, comme un navigateur.
		return mvc.perform(post("/api/v1/auth/connexion").with(csrf())
				.param("email", email).param("motDePasse", motDePasse)).andExpect(status().isOk())
				.andReturn().getResponse().getCookie("SESSION");
	}

	private JsonNode lire(ResultActions resultat) throws Exception {
		return json.readTree(resultat.andReturn().getResponse().getContentAsString());
	}

	private void repondre(String reponse) {
		doReturn(reponse).when(assistant).genererJson(eq(PromptAnalyseCv.EXTRACTION), anyString());
	}
}
