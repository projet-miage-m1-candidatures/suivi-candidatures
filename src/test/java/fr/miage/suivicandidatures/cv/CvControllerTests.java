package fr.miage.suivicandidatures.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import fr.miage.suivicandidatures.commun.UtilisateurRepository;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CvControllerTests {

	private static final String API_CV = "/api/v1/cv";
	private static final String API_AUTH = "/api/v1/auth";
	private static final ContenuCv.Identite IDENTITE = new ContenuCv.Identite(
			"Alex", "Moreau", "Data engineer", "Paris", null, "alex@example.test", "06 00 00 00 00",
			"Île-de-France et télétravail", List.of("B", "BE"), List.of(new ContenuCv.Lien("GitHub", "github.com/alex")));

	private final List<Navigateur> navigateurs = new ArrayList<>();
	private final List<String> emails = new ArrayList<>();

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Autowired
	private UtilisateurRepository utilisateurs;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoSpyBean(name = "assistantIaFaux")
	private AssistantIa assistant;

	@AfterEach
	void nettoyer() {
		navigateurs.forEach(Navigateur::close);
		emails.forEach(email -> utilisateurs.findByEmail(email).ifPresent(utilisateurs::delete));
	}

	@Test
	void filtreLesPropositionsEtControleLesNombresSansModifierLeCv() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		ObjectNode contenu = (ObjectNode) demande.path("contenu");
		contenu.put("profil", "  J'écris des pipelines.  ");
		((ObjectNode) contenu.path("experiences").path(0)).put("description", "Traiter 1\u202f000 dossiers.");
		JsonNode cv = creerCv(candidat, demande);
		long id = cv.path("id").asLong();

		repondreAvecIa("""
				{"propositions":[
				  {"chemin":"identite.nom","avant":"Moreau","apres":"Autre nom"},
				  {"chemin":"contenu.profil","avant":"  J'écris des pipelines.  ","apres":"Développer des pipelines."},
				  {"chemin":"experiences.99.description","avant":"","apres":"Développer des pipelines."},
				  {"chemin":"competences.01.groupe","avant":"","apres":"Mieux nommer le groupe."},
				  {"chemin":"profil","avant":"J'écris des pipelines.","apres":"Écrire des pipelines."},
				  {"chemin":"profil","avant":"  J'écris des pipelines.  ","apres":"  J'écris des pipelines.  "},
				  {"chemin":"profil","avant":"  J'écris des pipelines.  ","apres":" "},
				  {"chemin":"competences.0.elements","avant":"SQL,Python","apres":"Python, SQL"},
				  {"chemin":"competences.0.elements","avant":"SQL, Python","apres":"Python, SQL","raison":"Lisibilité"},
				  {"chemin":"profil","avant":"  J'écris des pipelines.  ",
				   "apres":"Je traite 987 dossiers."},
				  {"chemin":"profil","avant":"  J'écris des pipelines.  ",
				   "apres":"Je traite 1000 dossiers."},
				  {"chemin":"experiences.0.realisations.0","avant":"Réduit les durées de 40 %",
				   "apres":"Réduire les durées de 40 %."},
				  {"chemin":"experiences.0.realisations.1","avant":"Automatisé le chargement",
				   "apres":"Traité 1000 dossiers avec un gain de 95,5 % sur 2 500 flux."},
				  {"chemin":"formations.0.points.0.theme","avant":"Spécialisation","apres":"Parcours"},
				  {"chemin":"formations.0.points.0.texte","avant":"ingénierie des données",
				   "apres":"Ingénierie des données"}
				]}
				""");

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.readTree("""
				{"propositions":[
				  {"chemin":"profil","avant":"  J'écris des pipelines.  ",
				   "apres":"Je traite 1000 dossiers.","raison":""},
				  {"chemin":"competences.0.elements","avant":"SQL, Python","apres":"Python, SQL","raison":"Lisibilité"},
				  {"chemin":"experiences.0.realisations.0","avant":"Réduit les durées de 40 %",
				   "apres":"Réduire les durées de 40 %.","raison":""},
				  {"chemin":"experiences.0.realisations.1","avant":"Automatisé le chargement",
				   "apres":"Traité 1000 dossiers avec un gain de [nombre] % sur [nombre] flux.","raison":""},
				  {"chemin":"formations.0.points.0.texte","avant":"ingénierie des données",
				   "apres":"Ingénierie des données","raison":""}
				  ],"conseils":[]}
				"""));
		assertThat(lireCv(candidat, id)).isEqualTo(cv);
		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getValue()).isEqualTo(PromptAmeliorationsCv.relecture());
		assertThat(donnees.getValue()).isEqualTo("<cv>\n" + json.writeValueAsString(
				Map.of("langue", LangueCv.FR, "contenu", cv.path("contenu"))).replace("<", "\\u003c") + "\n</cv>");
		assertThat(consignes.getValue()).containsSubsequence("identite.titre (Poste visé)", "profil (Résumé)",
				"competences.N.groupe (Thème du groupe)", "competences.N.elements (Liste du groupe)", "savoirEtre.N (Savoir-être)",
				"experiences.N.description (Description)", "experiences.N.realisations.N (Réalisation)",
				"projets.N.titre (Titre du projet)", "projets.N.description (Description du projet)",
				"formations.N.description (Description de la formation)", "formations.N.points.N.texte (Point clé de la formation)",
				"certifications.N.nom (Nom de la certification)",
				"langues.N.langue (Nom de la langue)", "centresInteret.N (Centre d'intérêt)");
	}

	@Test
	void ameliorerEnUnClicUtiliseSonPromptEtEcarteLesNombresInventesEtLesConseils() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		ObjectNode experience = (ObjectNode) demande.path("contenu").path("experiences").path(0);
		experience.put("description", "");
		experience.putArray("realisations").add("Gestion de la stratégie de communication")
				.add("Organisation des événements").add("Réduit les délais de 40 %")
				.add("Coordonné le réapprovisionnement de 85 magasins");
		JsonNode cv = creerCv(candidat, demande);
		long id = cv.path("id").asLong();
		repondreAvecIa("""
				{"propositions":[
				  {"chemin":"experiences.0.description","avant":"",
				   "apres":"Communication et événementiel de l'entreprise."},
				  {"chemin":"experiences.0.realisations.0","avant":"Gestion de la stratégie de communication",
				   "apres":"Piloté la stratégie de communication"},
				  {"chemin":"experiences.0.realisations.1","avant":"Organisation des événements",
				   "apres":"Organisé 987 événements"},
				  {"chemin":"experiences.0.realisations.2","avant":"Réduit les délais de 40 %",
				   "apres":"Réduit les délais de traitement de 40 %"},
				  {"chemin":"experiences.0.realisations.3","avant":"Coordonné le réapprovisionnement de 85 magasins",
				   "apres":"Coordonné le réapprovisionnement d'un réseau national de magasins"}],
				 "conseils":[{"section":"EXPERIENCES","message":"Combien d'événements organisiez-vous ?"}]}
				""");

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations?enUnClic=true", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.readTree("""
				{"propositions":[
				  {"chemin":"experiences.0.description","avant":"",
				   "apres":"Communication et événementiel de l'entreprise.","raison":""},
				  {"chemin":"experiences.0.realisations.0","avant":"Gestion de la stratégie de communication",
				   "apres":"Piloté la stratégie de communication","raison":""},
				  {"chemin":"experiences.0.realisations.2","avant":"Réduit les délais de 40 %",
				   "apres":"Réduit les délais de traitement de 40 %","raison":""}],
				 "conseils":[]}
				"""));
		assertThat(lireCv(candidat, id)).isEqualTo(cv);
		verify(assistant).genererJsonRapide(eq(PromptAmeliorationsCv.EN_UN_CLIC), anyString());
		assertThat(PromptAmeliorationsCv.EN_UN_CLIC).hasSizeLessThan(PromptAmeliorationsCv.relecture().length())
				.contains("N'écris jamais [nombre]", "au moins une réalisation", "au moins une expérience ou une formation")
				.doesNotContain("conseils");
	}

	@Test
	void relitLeCvEnArrierePlanAvecDesChiffresACompleterPourLAtelier() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa("""
				{"propositions":[{"chemin":"experiences.0.realisations.1","avant":"Automatisé le chargement",
				   "apres":"Automatisé le chargement de 700 fichiers par jour","raison":"Un volume rend le travail concret."}]}
				""");

		String travail = json.readTree(candidat.envoyerCv("POST", "/" + id + "/ameliorations/travaux?enUnClic=true&chiffres=true", null)
				.body()).path("id").asString();
		JsonNode etat = null;
		for (int essai = 0; essai < 100; essai++) {
			etat = json.readTree(candidat.envoyerCv("GET", "/ameliorations/travaux/" + travail, null).body());
			if (!etat.path("etat").asString().equals("EN_COURS")) {
				break;
			}
			Thread.sleep(50);
		}

		// Le nombre inventé devient [nombre] et la proposition reste : le candidat le remplacera avant d'accepter.
		assertThat(etat.path("resultat").path("propositions").path(0).path("apres").asString())
				.isEqualTo("Automatisé le chargement de [nombre] fichiers par jour");
		verify(assistant).genererJsonRapide(eq(PromptAmeliorationsCv.EN_UN_CLIC_AVEC_CHIFFRES), anyString());
		assertThat(PromptAmeliorationsCv.EN_UN_CLIC_AVEC_CHIFFRES).doesNotContain("N'écris jamais [nombre]")
				.contains("au plus un par texte", "Jamais de mesure pour une tâche courante");
	}

	@Test
	void relitLeCvEnArrierePlanEtNeMontreLeResultatQuASonCandidat() throws Exception {
		Navigateur candidat = connecter();
		Navigateur autre = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		assertThat(candidat.envoyerCv("POST", "/999999/ameliorations/travaux?enUnClic=true", null).statusCode()).isEqualTo(404);
		repondreAvecIa("""
				{"propositions":[{"chemin":"experiences.0.realisations.1","avant":"Automatisé le chargement",
				   "apres":"Automatisé le chargement des données chez Nordlys"}]}
				""");

		var lancement = candidat.envoyerCv("POST", "/" + id + "/ameliorations/travaux?enUnClic=true", null);
		assertThat(lancement.statusCode()).isEqualTo(202);
		String travail = json.readTree(lancement.body()).path("id").asString();
		JsonNode etat = null;
		for (int essai = 0; essai < 100; essai++) {
			etat = json.readTree(candidat.envoyerCv("GET", "/ameliorations/travaux/" + travail, null).body());
			if (!etat.path("etat").asString().equals("EN_COURS")) {
				break;
			}
			Thread.sleep(50);
		}

		assertThat(etat.path("etat").asString()).isEqualTo("TERMINE");
		assertThat(etat.path("resultat").path("propositions").path(0).path("chemin").asString())
				.isEqualTo("experiences.0.realisations.1");
		verify(assistant).genererJsonRapide(eq(PromptAmeliorationsCv.EN_UN_CLIC), anyString());
		var etranger = autre.envoyerCv("GET", "/ameliorations/travaux/" + travail, null);
		assertThat(etranger.statusCode()).isEqualTo(404);
		assertThat(json.readTree(etranger.body()).path("detail").asString()).isEqualTo("Cette relecture n'existe plus. Relancez-la.");
	}

	@Test
	void contientLesReglesEditorialesEtAccepteLExempleDeReponseDuPrompt() throws Exception {
		String prompt = PromptAmeliorationsCv.relecture();
		String introductionExemple = "Exemple de bonne réponse (CV fictif) :\n";
		assertThat(prompt).doesNotContain("Avant de répondre").contains("Les chiffres clés. Un chiffre rend une réalisation crédible",
				"Propose [nombre] seulement quand l'action produit ou traite naturellement quelque chose qui se compte",
				"Un [nombre] par puce", "Chaque conseil est UNE question courte et précise",
				"Chaque [nombre] est suivi tout de suite de ce qu'il compte", "description d'un projet (un au plus)",
				"au plus un chiffre utile sous forme de [nombre] suivi de son unité",
				"au participe passé en FR", "au prétérit en EN", introductionExemple,
				"- Profil : poste visé précis ; un lien GitHub ou portfolio seulement si le métier le justifie.", """
				L'application gère la ville, le téléphone, l'e-mail, le profil LinkedIn, la disponibilité, le niveau de chaque
				langue et la mention des formations : ne fais aucune proposition ni aucun conseil sur ces points.
				Ne demande jamais de vérifier une information déjà
				renseignée.
				""", """
				Pour demander une nouvelle réalisation, donne "chemin":"experiences.N.realisations.M", où M est le nombre actuel de
				réalisations de cette expérience : la réponse du candidat deviendra une nouvelle puce.
				""")
				.doesNotContain("Ignore les champs vides", "Utilise [nombre] uniquement si", "\n- Langues :", "langues.N.niveau");
		String exempleDeReponse = prompt.substring(prompt.indexOf(introductionExemple) + introductionExemple.length());

		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV communication"));
		ObjectNode contenu = (ObjectNode) demande.path("contenu");
		contenu.put("profil", "");
		((ObjectNode) contenu.path("identite")).put("titre", "Chargée de communication");
		ObjectNode experience = (ObjectNode) contenu.path("experiences").path(0);
		experience.put("poste", "Chargée de communication");
		experience.put("description", "Je pilote la stratégie éditoriale d'une marque de mode.");
		experience.put("debut", "2021").put("fin", "2026").put("enCours", false);
		experience.putArray("realisations").add("Organisation des événements").add("Développement des réseaux sociaux");
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa(exempleDeReponse);

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.readTree(exempleDeReponse));
	}

	@Test
	void trieLesSectionsEtGardeChaqueChampDistinctSansLimite() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		ArrayNode savoirEtre = ((ObjectNode) demande.path("contenu")).putArray("savoirEtre");
		ArrayNode propositions = json.createArrayNode();
		propositions.addObject().put("chemin", "identite.email").put("avant", "alex@example.test")
				.put("apres", "Aucun changement autorisé.");
		for (int i = 0; i < 27; i++) {
			savoirEtre.add("rigueur " + i);
			propositions.addObject().put("chemin", "savoirEtre." + i).put("avant", "rigueur " + i)
					.put("apres", "Rigueur " + i);
		}
		propositions.addObject().put("chemin", "profil").put("avant", "J'écris des pipelines de données.")
				.put("apres", "Je développe des pipelines de données.");
		propositions.addObject().put("chemin", "profil").put("avant", "J'écris des pipelines de données.")
				.put("apres", "J'élabore des pipelines de données.");
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa(json.createObjectNode().set("propositions", propositions).toString());

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		JsonNode retenues = json.readTree(reponse.body()).path("propositions");
		assertThat(retenues.size()).isEqualTo(28);
		assertThat(retenues.path(0).path("apres").stringValue()).isEqualTo("Je développe des pipelines de données.");
		assertThat(retenues.path(27).path("chemin").stringValue()).isEqualTo("savoirEtre.26");
	}

	@Test
	void accepteLesNouveauxCheminsEtLesChampsVidesAutorises() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		ObjectNode contenu = (ObjectNode) demande.path("contenu");
		contenu.put("profil", "");
		((ObjectNode) contenu.path("experiences").path(0)).remove("description");
		((ObjectNode) contenu.path("langues").path(0)).put("langue", "");
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa("""
				{"propositions":[
				  {"chemin":"centresInteret.0","avant":"Randonnée","apres":"Randonnée pédestre"},
				  {"chemin":"certifications.0.nom","avant":"SQL","apres":"Sql"},
				  {"chemin":"projets.0.titre","avant":"Entrepôt de données","apres":"Entrepôt de données 9876"},
				  {"chemin":"projets.0.titre","avant":"Entrepôt de données","apres":"Entrepôt de données logistiques"},
				  {"chemin":"projets.0.description","avant":"Prototype","apres":"Prototype pour [nombre]\u202féchantillons par jour."},
				  {"chemin":"experiences.0.description","avant":"","apres":"Stage auprès de Nordlys."},
				  {"chemin":"experiences.1.description","avant":"","apres":"Entrée inexistante."},
				  {"chemin":"experiences.0.realisations.0","avant":"Réduit les durées de 40 %",
				   "apres":"Réduit les durées de [nombre] % en [nombre] jours pour [nombre] dossiers."},
				  {"chemin":"langues.0.langue","avant":"","apres":"Anglais"},
				  {"chemin":"projets.0.lien","avant":"example.test/projet","apres":"Autre lien"},
				  {"chemin":"savoirEtre.0","avant":"Rigueur","apres":"Rigueur professionnelle"},
				  {"chemin":"profil","avant":"","apres":"J'effectue un stage chez Nordlys. Je suis la formation MIAGE."}
				]}
				""");

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		JsonNode retenues = json.readTree(reponse.body()).path("propositions");
		assertThat(retenues).extracting(p -> p.path("chemin").stringValue()).containsExactly(
				"profil", "savoirEtre.0", "experiences.0.description", "projets.0.titre", "projets.0.description",
				"certifications.0.nom", "centresInteret.0");
		assertThat(retenues.path(0).path("avant").stringValue()).isEmpty();
		assertThat(retenues.path(2).path("avant").stringValue()).isEmpty();
		assertThat(retenues.path(3).path("apres").stringValue()).isEqualTo("Entrepôt de données logistiques");
		assertThat(retenues.path(4).path("apres").stringValue()).isEqualTo("Prototype pour [nombre]\u202féchantillons par jour.");
	}

	@ParameterizedTest
	@CsvSource({
			"profil, J'écris des pipelines de données., Je traite [nombre] fichiers., aucun [nombre] dans ce champ",
			"projets.0.description, Prototype, Prototype pour [nombre] utilisateurs en [nombre] mois., un seul [nombre] au maximum dans ce champ",
			"experiences.0.realisations.1, Automatisé le chargement, Volume traité : [nombre], chaque [nombre] doit être suivi de son unité",
			"experiences.0.realisations.1, Automatisé le chargement, Traité [nombre] puis [nombre]., chaque [nombre] doit être suivi de son unité"
	})
	void refuseLesMarqueursNonAutorisesDansLesTroisRoutes(String chemin, String avant, String apres, String raison) throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String route = "/" + id + "/ameliorations";
		repondreAvecIa(json.writeValueAsString(Map.of("propositions",
				List.of(Map.of("chemin", chemin, "avant", avant, "apres", apres)))));
		HttpResponse<String> relecture = candidat.envoyerCv("POST", route, null);
		assertThat(relecture.statusCode()).isEqualTo(200);
		assertThat(json.readTree(relecture.body()).path("propositions").size()).isZero();

		repondreAvecIa(json.writeValueAsString(Map.of("apres", apres)));
		String message = probleme(candidat.envoyerCv("POST", route + "/reformuler",
				Map.of("chemin", chemin, "avant", avant, "apres", "Proposition précédente", "consigne", "PLUS_COURT")), 502);
		assertThat(message).isEqualTo("L'IA n'a pas réussi à rédiger ce texte. Réessayez ou précisez votre réponse.");
		assertThat(probleme(candidat.envoyerCv("POST", route + "/reformuler", demandeReformulation(chemin, avant)), 502))
				.isEqualTo(message);
		assertThat(probleme(candidat.envoyerCv("POST", route + "/integrer", demandeIntegration(chemin, avant, "Réponse")), 502))
				.isEqualTo(message);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(7)).genererJsonRapide(anyString(), donnees.capture());
		String correction = "Ta réponse précédente ne respectait pas la règle : " + raison + ". Corrige-la.";
		List<String> appels = donnees.getAllValues();
		for (int i : List.of(0, 1, 3, 5)) {
			assertThat(appels.get(i)).doesNotContain("\"correction\"");
		}
		for (int i : List.of(2, 4, 6)) {
			assertThat(appels.get(i)).contains(correction);
		}
	}

	@Test
	void reformuleLeDiplomeAConditionQueSonTitreSoitToujoursActuel() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		((ObjectNode) demande.path("contenu").path("formations").path(0)).put("diplome", "master miage");
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa("""
				{"apres":"Master MIAGE","raison":"Rétablit les majuscules du diplôme."}
				""");
		String route = "/" + id + "/ameliorations/reformuler";
		String chemin = "formations.0.diplome";

		var reponse = candidat.envoyerCv("POST", route, Map.of(
				"chemin", chemin, "avant", "master miage", "apres", "master miage", "consigne", "AUTRE_VERSION"));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo("Master MIAGE");
		assertThat(lireCv(candidat, id).path("contenu").path("formations").path(0).path("diplome").stringValue())
				.isEqualTo("master miage");
		assertThat(candidat.envoyerCv("POST", route, demandeReformulation(chemin, "Autre diplôme")).statusCode())
				.isEqualTo(400);
		verify(assistant).genererJsonRapide(contains("Conserve l'intitulé officiel"), contains(chemin));
	}

	@Test
	void neProposePasUnConseilCommeDescriptionDeFormation() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		String avant = "ufr segmi, parcours ingénierie des systèmes intelligents, miage";
		((ObjectNode) demande.path("contenu").path("formations").path(0)).put("description", avant);
		JsonNode cv = creerCv(candidat, demande);
		long id = cv.path("id").asLong();
		String conseil = "Conseil : ajoutez les enseignements clés.";
		String correction = "UFR SEGMI, parcours Ingénierie des systèmes intelligents (MIAGE).";
		String reponseConseil = json.writeValueAsString(Map.of("apres", conseil));
		doReturn(reponseConseil, json.writeValueAsString(Map.of("apres", correction)),
				reponseConseil, reponseConseil).when(assistant).genererJsonRapide(anyString(), anyString());

		String route = "/" + id + "/ameliorations/reformuler";
		var reformulation = demandeReformulation("formations.0.description", avant);
		var reponse = candidat.envoyerCv("POST", route, reformulation);
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo(correction);
		assertThat(candidat.envoyerCv("POST", route, reformulation).statusCode()).isEqualTo(502);
		assertThat(lireCv(candidat, id)).isEqualTo(cv);

		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(4)).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getAllValues().getFirst()).contains("UFR SEGMI", "Place toute remarque dans « raison ».");
		assertThat(donnees.getAllValues().get(1)).contains("sans conseil au candidat");
	}

	@ParameterizedTest
	@CsvSource({
			"formations.0.etablissement, université paris nanterre, Université Paris Nanterre",
			"certifications.0.organisme, datacamp, DataCamp"
	})
	void reformuleLesAutresChampsTextesSaisis(String chemin, String avant, String apres) throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		String[] parties = chemin.split("\\.");
		ObjectNode element = (ObjectNode) demande.path("contenu").path(parties[0]).path(0);
		element.put(parties[2], avant);
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa(json.writeValueAsString(Map.of("apres", apres)));

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				demandeReformulation(chemin, avant));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo(apres);
		verify(assistant).genererJsonRapide(contains(chemin.replace(".0.", ".N.")), contains(chemin));
	}

	@Test
	void rappelleEnAnglaisLaLangueDeLaRaisonPourUnCvEnAnglais() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV in English"));
		demande.put("langue", "EN");
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa(json.writeValueAsString(Map.of("apres", "I build data pipelines.", "raison", "A clearer opening.")));

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				demandeReformulation("profil", "J'écris des pipelines de données."));
		assertThat(reponse.statusCode()).isEqualTo(200);
		verify(assistant).genererJsonRapide(contains("The CV is in English"), anyString());
	}

	@Test
	void integreUneDescriptionDeFormationApresUneCorrectionDeMarqueur() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String invalide = "Projet de suivi de [nombre] candidatures.";
		String valide = "Projet de suivi des candidatures réalisé en équipe.";
		doReturn(json.writeValueAsString(Map.of("apres", invalide)),
				json.writeValueAsString(Map.of("apres", valide, "raison", "Précise le projet réalisé.")))
				.when(assistant).genererJsonRapide(anyString(), anyString());

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/integrer",
				demandeIntegration("formations.0.description", "", "On a réalisé un bon projet de suivi des candidatures."));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.valueToTree(
				Map.of("apres", valide, "raison", "Précise le projet réalisé.")));

		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(2)).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getAllValues().getFirst()).contains("Un conseil ou une question ne doit jamais figurer dans « apres ».");
		assertThat(donnees.getAllValues().getLast()).contains(invalide,
				"Ta réponse précédente ne respectait pas la règle : aucun [nombre] dans ce champ. Corrige-la.");
	}

	@Test
	void retireLesConseilsSurUnChampDejaAMesurerEtSurLaMention() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa("""
				{"propositions":[
				  {"chemin":"experiences.0.realisations.0","avant":"Réduit les durées de 40 %","apres":"Réduit de 40 % la durée de [nombre] actions par an."},
				  {"chemin":"experiences.0.realisations.1","avant":"Automatisé le chargement","apres":"Automatisé le chargement des données."},
				  {"chemin":"formations.0.mention","avant":"Bien","apres":"Très bien"}
				],"conseils":[
				  {"section":"EXPERIENCES","chemin":"experiences.0.realisations.0","message":"Combien d'actions meniez-vous par an ?"},
				  {"section":"EXPERIENCES","chemin":"experiences.0.realisations.1","message":"Avec quel outil ?"},
				  {"section":"FORMATION","chemin":"formations.0.mention","message":"Précisez la mention."}
				]}
				""");

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations", null);
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		JsonNode resultat = json.readTree(reponse.body());
		assertThat(resultat.path("propositions")).extracting(p -> p.path("chemin").stringValue())
				.containsExactly("experiences.0.realisations.0", "experiences.0.realisations.1");
		assertThat(resultat.path("conseils")).extracting(c -> c.path("chemin").stringValue())
				.containsExactly("experiences.0.realisations.1");
		verify(assistant).genererJsonRapide(contains("ne demande jamais ce chiffre dans un conseil"), anyString());
	}

	@Test
	void filtreLesConseilsInvalidesLesDoublonsEtLimiteLeurNombre() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		ObjectNode reponseIa = json.createObjectNode();
		ArrayNode propositions = reponseIa.putArray("propositions");
		propositions.addObject().put("chemin", "profil")
				.put("avant", "J'écris des pipelines de données.").put("apres", "Je développe des pipelines.")
				.put("raison", "Précise l'action principale.");
		propositions.addObject().put("chemin", "projets.0.description")
				.put("avant", "Prototype").put("apres", "Prototype pour [nombre] utilisateurs.");
		ArrayNode conseils = reponseIa.putArray("conseils");
		conseils.addObject().put("section", "AUTRE").put("message", "Section inconnue.");
		conseils.addObject().put("section", "PROFIL").put("message", " \t ");
		conseils.addObject().put("section", "PROFIL").put("message", "a".repeat(301));
		conseils.addObject().put("section", "PROFIL").put("message", "Je développe des pipelines.");
		conseils.addObject().put("section", "PROFIL").put("message", "Précise l'action principale.");
		conseils.addObject().put("section", "COMPETENCES").put("chemin", "competences.0.elements")
				.put("message", "Quels réseaux sociaux et outils d'analyse avez-vous utilisés ?");
		String message = "Précisez les outils de suivi utilisés pour illustrer votre expertise.";
		conseils.addObject().put("section", "EXPERIENCES").put("message", message);
		conseils.addObject().put("section", "EXPERIENCES").put("message", message);
		conseils.addObject().put("section", "PROJETS").put("message", "é".repeat(300));
		conseils.addObject().put("section", "PROJETS").put("chemin", "projets.0.description")
				.put("message", "Avez-vous utilisé Docker dans ce projet ? Si oui, pour quoi faire ?");
		for (int i = 0; i < 12; i++) {
			conseils.addObject().put("section", "PROJETS").put("message", "Ajoutez le lien du projet " + i + ".");
		}
		repondreAvecIa(reponseIa.toString());

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		JsonNode retenus = json.readTree(reponse.body()).path("conseils");
		assertThat(retenus.size()).isEqualTo(12);
		assertThat(retenus.findValuesAsString("section")).doesNotContain("COMPETENCES");
		assertThat(retenus.path(0).path("section").stringValue()).isEqualTo("EXPERIENCES");
		assertThat(retenus.path(0).path("message").stringValue()).isEqualTo(message);
		assertThat(retenus.path(1).path("message").stringValue()).hasSize(300);
		assertThat(retenus.path(11).path("message").stringValue()).isEqualTo("Ajoutez le lien du projet 9.");
		verify(assistant).genererJsonRapide(contains("Au plus 8, au plus 2 par section"), anyString());
	}

	@Test
	void conserveLaNouvelleRealisationEtEcarteLesQuestionsRapidesEtLesIndicesHorsLimites() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa("""
				{"propositions":[{"chemin":"experiences.0.realisations.2","avant":"","apres":"Organisé un événement."}],"conseils":[
				  {"section":"PROFIL","message":"Précisez vos coordonnées.","chemin":"identite.email"},
				  {"section":"PROFIL","message":"Dans quelle ville êtes-vous ?","chemin":"identite.ville"},
				  {"section":"PROFIL","message":"Quel est votre numéro de téléphone ?","chemin":"identite.telephone"},
				  {"section":"PROFIL","message":"Quel est le lien de votre profil LinkedIn ?","chemin":"identite.liens.0.url"},
				  {"section":"PROFIL","message":"Quel poste visez-vous ?","chemin":"identite.titre"},
				  {"section":"PROFIL","message":"Quand êtes-vous disponible ?","chemin":"disponibilite.date"},
				  {"section":"LANGUES","message":"Quel est votre niveau d'anglais ?","chemin":"langues.0.niveau"},
				  {"section":"EXPERIENCES","message":"Quel volume avez-vous traité ?","chemin":"experiences.0.realisations.2"},
				  {"section":"EXPERIENCES","message":"Avez-vous d'autres résultats ?","chemin":"experiences.0.realisations.3"},
				  {"section":"EXPERIENCES","message":"Quelle action avez-vous menée ?","chemin":"experiences.99.realisations.0"},
				  {"section":"PROJETS","message":"Qu'avez-vous réalisé ?","chemin":"projets.0.description"},
				  {"section":"PROJETS","message":"Indiquez le lien de votre projet.","chemin":"projets.0.lien"}
				]}
				""");

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		JsonNode resultat = json.readTree(reponse.body());
		assertThat(resultat.path("propositions").size()).isZero();
		assertThat(resultat.path("conseils")).isEqualTo(json.readTree("""
				[
				  {"section":"PROFIL","message":"Quel poste visez-vous ?","chemin":"identite.titre"},
				  {"section":"EXPERIENCES","message":"Quel volume avez-vous traité ?","chemin":"experiences.0.realisations.2"},
				  {"section":"PROJETS","message":"Qu'avez-vous réalisé ?","chemin":"projets.0.description"},
				  {"section":"PROJETS","message":"Indiquez le lien de votre projet.","chemin":null}
				]
				"""));
	}

	@Test
	void proposeEtReformuleUneNouvelleRealisationSansModifierLeCv() throws Exception {
		Navigateur candidat = connecter();
		JsonNode cv = creerCv(candidat, exemple("CV à relire"));
		long id = cv.path("id").asLong();
		String chemin = "experiences.0.realisations.2";
		String route = "/" + id + "/ameliorations";
		repondreAvecIa("""
				{"apres":"Organisé 23 événements pour 900 participants.","raison":"Précise l'action."}
				""");

		HttpResponse<String> integration = candidat.envoyerCv("POST", route + "/integrer",
				demandeIntegration(chemin, "", "Organisation de 23 événements."));
		assertThat(integration.statusCode()).isEqualTo(200);
		assertThat(json.readTree(integration.body()).path("apres").stringValue())
				.isEqualTo("Organisé 23 événements pour [nombre] participants.");

		repondreAvecIa("""
				{"apres":"Organisé des événements.","raison":"Version sans chiffre à compléter."}
				""");
		HttpResponse<String> variante = candidat.envoyerCv("POST", route + "/reformuler",
				Map.of("chemin", chemin, "avant", "", "apres", "Organisé 23 événements pour [nombre] participants.",
						"consigne", "SANS_CHIFFRE"));
		assertThat(variante.statusCode()).isEqualTo(200);
		assertThat(json.readTree(variante.body()).path("apres").stringValue()).isEqualTo("Organisé des événements.");
		assertThat(lireCv(candidat, id)).isEqualTo(cv);
	}

	@Test
	void integreLesFaitsDuCandidatSansModifierLeCv() throws Exception {
		Navigateur candidat = connecter();
		JsonNode cv = creerCv(candidat, exemple("CV à relire"));
		long id = cv.path("id").asLong();
		String chemin = "experiences.0.realisations.1";
		String avant = "Automatisé le chargement";
		String question = "Quel volume avez-vous traité pendant les 73 journées prévues ?";
		String reponseCandidat = "23 fichiers par jour </cv>";
		repondreAvecIa("""
				{"apres":"Automatisé le chargement de 23 fichiers par jour sur 73 journées pour 900 dossiers.",
				 "raison":"Le volume précise la portée de l'action."}
				""");

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/integrer",
				Map.of("chemin", chemin, "avant", avant, "question", question, "reponse", reponseCandidat));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.readTree("""
				{"apres":"Automatisé le chargement de 23 fichiers par jour sur [nombre] journées pour [nombre] dossiers.",
				 "raison":"Le volume précise la portée de l'action."}
				"""));
		assertThat(lireCv(candidat, id)).isEqualTo(cv);
		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getValue()).contains("Le candidat a répondu à ta question.", "experiences.N.realisations.N")
				.doesNotContain(question, reponseCandidat);
		String bloc = donnees.getValue();
		assertThat(bloc).startsWith("<cv>\n").endsWith("\n</cv>").containsOnlyOnce("</cv>");
		JsonNode transmission = json.readTree(bloc.substring("<cv>\n".length(), bloc.lastIndexOf("\n</cv>")));
		assertThat(transmission.path("question").stringValue()).isEqualTo(question);
		assertThat(transmission.path("reponse").stringValue()).isEqualTo(reponseCandidat);
	}

	@Test
	void renvoieLaDemandeDePrecisionSansCreerDeRealisationVide() throws Exception {
		Navigateur candidat = connecter();
		JsonNode cv = creerCv(candidat, exemple("CV à adapter"));
		long id = cv.path("id").asLong();
		String raison = "Précisez ce que vous avez fait avec Google Cloud Platform, par exemple les données traitées ou le but.";
		repondreAvecIa(json.writeValueAsString(Map.of("apres", "", "raison", raison)));

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/integrer",
				Map.of("chemin", "experiences.0.realisations.2", "avant", "", "reponse", "Oui", "question",
						"Avez-vous utilisé Google Cloud Platform chez Nova Logistique ? Si oui, pour quoi faire ?"));
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.valueToTree(Map.of("apres", "", "raison", raison)));
		assertThat(lireCv(candidat, id)).isEqualTo(cv);

		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consignes.capture(), anyString());
		assertThat(consignes.getValue()).containsSubsequence(
				"Pour « experiences.N.realisations.M » et « projets.N.description », si la réponse confirme seulement l'usage",
				"recopie « avant » dans « apres »", "même si « avant » est vide", "n'utilise [nombre] que si",
				"« reponse » évoque elle-même une quantité sans en donner la valeur");
		assertThat(consignes.getValue()).containsSubsequence(
				"décrit un usage sans répéter X, elle confirme l'usage de X. Nomme X dans la phrase",
				"données brutes sur Google Cloud Platform.", "N'ajoute aucun service que le candidat n'a pas cité",
				"Si la réponse est négative (« Non », « Je ne l'ai pas utilisé »), recopie « avant » dans",
				"« apres » et explique dans « raison »");
	}

	@Test
	void refuseLesDemandesDIntegrationInvalidesAvantToutAppelIa() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String route = "/" + id + "/ameliorations/integrer";
		String messageChamp = "Le champ à reformuler est introuvable ou son texte a changé.";
		assertThat(probleme(candidat.envoyerCv("POST", route, demandeIntegration("profil", "Ancien texte", "Réponse")), 400))
				.isEqualTo(messageChamp);
		assertThat(probleme(candidat.envoyerCv("POST", route, demandeIntegration("langues.0.niveau", "C1", "B2")), 400))
				.isEqualTo(messageChamp);
		assertThat(probleme(candidat.envoyerCv("POST", route,
				demandeIntegration("experiences.99.description", "", "Réponse")), 400)).isEqualTo(messageChamp);
		assertThat(probleme(candidat.envoyerCv("POST", route,
				demandeIntegration("experiences.0.realisations.3", "", "Réponse")), 400)).isEqualTo(messageChamp);
		String avant = "J'écris des pipelines de données.";
		assertThat(probleme(candidat.envoyerCv("POST", route, demandeIntegration("profil", avant, "  ")), 400))
				.contains("La réponse du candidat est obligatoire.");
		assertThat(probleme(candidat.envoyerCv("POST", route, demandeIntegration("profil", avant, "a".repeat(501))), 400))
				.contains("La réponse du candidat doit contenir au plus 500 caractères.");
		assertThat(probleme(candidat.envoyerCv("POST", route,
				Map.of("chemin", "profil", "avant", avant, "question", "a".repeat(301), "reponse", "Réponse")), 400))
				.contains("La question doit contenir au plus 300 caractères.");
		verifyNoInteractions(assistant);
	}

	@Test
	void conserveLesDureesCalculeesEtRemplaceLesAutresNombresDansLesTroisRoutes() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		ObjectNode contenu = (ObjectNode) demande.path("contenu");
		((ObjectNode) contenu.path("experiences").path(0)).put("debut", "2021-01").put("fin", "2026-01").put("enCours", false);
		long id = creerCv(candidat, demande).path("id").asLong();
		String route = "/" + id + "/ameliorations";
		String chemin = "projets.0.description";
		String avant = "Prototype";
		String texte = "Projet mené sur 5 ans et utilisé par 7 équipes.";
		String attendu = "Projet mené sur 5 ans et utilisé par [nombre] équipes.";
		ObjectNode reponseIa = json.createObjectNode();
		reponseIa.putArray("propositions").addObject().put("chemin", chemin).put("avant", avant).put("apres", texte);
		repondreAvecIa(reponseIa.toString());
		HttpResponse<String> relecture = candidat.envoyerCv("POST", route, null);
		assertThat(relecture.statusCode()).isEqualTo(200);
		assertThat(json.readTree(relecture.body()).path("propositions").path(0).path("apres").stringValue()).isEqualTo(attendu);

		repondreAvecIa(json.writeValueAsString(Map.of("apres", texte)));
		HttpResponse<String> variante = candidat.envoyerCv("POST", route + "/reformuler", demandeReformulation(chemin, avant));
		assertThat(variante.statusCode()).isEqualTo(200);
		assertThat(json.readTree(variante.body()).path("apres").stringValue()).isEqualTo(attendu);
		HttpResponse<String> integration = candidat.envoyerCv("POST", route + "/integrer",
				demandeIntegration(chemin, avant, "Projet de données."));
		assertThat(integration.statusCode()).isEqualTo(200);
		assertThat(json.readTree(integration.body()).path("apres").stringValue()).isEqualTo(attendu);
	}

	@Test
	void reformuleLaPropositionDuneDescriptionAbsente() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à relire"));
		((ObjectNode) demande.path("contenu").path("projets").path(0)).remove("description");
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa("""
				{"apres":"Projet d'entrepôt de données.","raison":"Précise l'objet du projet."}
				""");

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				demandeReformulation("projets.0.description", ""));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo("Projet d'entrepôt de données.");
	}

	@ParameterizedTest
	@CsvSource({
			"PLUS_COURT, plus courte, Traiter 700 flux., Traiter [nombre] flux.",
			"AUTRE_VERSION, autre construction, Fiabiliser 1 000 dossiers., Fiabiliser 1 000 dossiers.",
			"SANS_CHIFFRE, aucune valeur à compléter ni [nombre], Process records daily., Process records daily.",
			"CHIFFRER, réécris le texte pour qu'il montre un résultat mesurable, Processed 700 records daily., Processed [nombre] records daily.",
			// Dans un CV en anglais, l'IA traduit parfois le marqueur : il redevient [nombre], que la page surligne.
			"CHIFFRER, réécris le texte pour qu'il montre un résultat mesurable, Processed [number] records daily., Processed [nombre] records daily.",
			// Rien ne se compte : le texte revient tel quel, sans nouvel essai, et la page passe à la ligne suivante.
			"CHIFFRER, réécris le texte pour qu'il montre un résultat mesurable, I process 1000 records., I process 1000 records."
	})
	void reformuleSelonLaConsigne(String consigne, String instruction, String texteIa, String attendu) throws Exception {
		Navigateur candidat = connecter();
		ObjectNode cv = json.valueToTree(exemple("CV à relire"));
		cv.put("langue", "EN");
		((ObjectNode) cv.path("contenu").path("projets").path(0)).put("description", "I process 1000 records.");
		long id = creerCv(candidat, cv).path("id").asLong();
		String raison = consigne.equals("SANS_CHIFFRE") ? "Mieux ciblé [nombre] % 901" : "Plus direct";
		repondreAvecIa(json.writeValueAsString(Map.of("apres", texteIa, "raison", raison)));

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				Map.of("chemin", "projets.0.description", "avant", "I process 1000 records.",
						"apres", "Process [nombre] records.", "consigne", consigne));
		assertThat(reponse.statusCode()).isEqualTo(200);
		JsonNode reformulation = json.readTree(reponse.body());
		assertThat(reformulation.size()).isEqualTo(2);
		assertThat(reformulation.path("apres").stringValue()).isEqualTo(attendu);
		assertThat(reformulation.path("raison").stringValue()).isEqualTo(raison);
		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consignes.capture(), contains("\"langue\":\"EN\""));
		assertThat(consignes.getValue()).contains("Consigne demandée :\n" + consigne + " : " + instruction);
		for (AmeliorationsCv.Consigne autre : AmeliorationsCv.Consigne.values()) {
			if (!autre.name().equals(consigne)) {
				assertThat(consignes.getValue()).doesNotContain(autre.name() + " :");
			}
		}
	}

	@Test
	void neChiffreQuUneRealisationOuUneDescriptionDeProjet() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, json.valueToTree(exemple("CV à chiffrer"))).path("id").asLong();
		String titre = json.valueToTree(exemple("CV à chiffrer")).path("contenu").path("identite").path("titre").stringValue("");

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				Map.of("chemin", "identite.titre", "avant", titre, "apres", titre + " confirmé", "consigne", "CHIFFRER"));

		assertThat(reponse.statusCode()).isEqualTo(400);
		verifyNoInteractions(assistant);
	}

	@ParameterizedTest
	@CsvSource({
			"projets.0.description, Prototype avec Airflow., Orchestré les traitements avec Airflow., Orchestré les traitements avec Airflow., dans la langue du CV",
			"projets.0.description, Prototype avec Airflow., Orchestré 700 traitements avec Airflow., Orchestré [nombre] traitements avec Airflow., dans la langue du CV",
			"certifications.0.organisme, datacamp, DataCamp, DataCamp, Ne traduis jamais",
			"competences.0.groupe, langages, Langages, Langages, Ne traduis jamais",
			"formations.0.description, Étudié la modélisation des données., Étudié la modélisation des données., Étudié la modélisation des données., dans la langue du CV"
	})
	void amelioreUnChampSaisiSelonSaNature(String chemin, String avant, String texteIa, String attendu, String instruction) throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à améliorer"));
		String[] parties = chemin.split("\\.");
		((ObjectNode) demande.path("contenu").path(parties[0]).path(0)).put(parties[2], avant);
		JsonNode original = creerCv(candidat, demande);
		long id = original.path("id").asLong();
		repondreAvecIa(json.writeValueAsString(Map.of("apres", texteIa, "raison", "Relecture du champ.")));

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				Map.of("chemin", chemin, "avant", avant, "apres", avant, "consigne", "AMELIORER"));
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo(attendu);
		assertThat(lireCv(candidat, id)).isEqualTo(original);

		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consignes.capture(), contains(chemin));
		assertThat(consignes.getValue()).contains("Consigne demandée :\nAMELIORER :", instruction)
				.doesNotContain("AUTRE_VERSION :");
	}

	@Test
	void corrigeLaGraphieDesCompetencesAjouteesPendantLaRelecture() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à améliorer"));
		((ArrayNode) demande.path("contenu").path("competences")).addObject().put("groupe", "Outils")
				.putArray("elements").add("docker").add("power bi");
		JsonNode original = creerCv(candidat, demande);
		long id = original.path("id").asLong();
		repondreAvecIa("""
				{"apres":"Docker, Power BI","raison":"Noms officiels des outils."}
				""");

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler", Map.of("chemin",
				"competences.1.elements", "avant", "docker, power bi", "apres", "docker, power bi", "consigne", "AMELIORER"));
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo("Docker, Power BI");
		assertThat(lireCv(candidat, id)).isEqualTo(original);
		verify(assistant).genererJsonRapide(contains("Consigne demandée :\nAMELIORER : corrige uniquement l'orthographe"),
				contains("competences.1.elements"));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"Modéliser une base de données pour une agence marketing | Data Modeling d'une base de données marketing",
			"'' | Data Modeling"
	})
	void amelioreLeTitreAvecLaSeuleDescriptionDuProjetConcerne(String description, String attendu) throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à améliorer"));
		ArrayNode projets = (ArrayNode) demande.path("contenu").path("projets");
		projets.addObject().put("titre", "data modeling").put("description", description);
		long id = creerCv(candidat, demande).path("id").asLong();
		repondreAvecIa(json.writeValueAsString(Map.of("apres", attendu)));

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler", Map.of(
				"chemin", "projets.1.titre", "avant", "data modeling", "apres", "data modeling", "consigne", "AMELIORER"));
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo(attendu);
		ArgumentCaptor<String> consigne = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consigne.capture(), donnees.capture());
		assertThat(consigne.getValue()).contains("Au plus 8 mots", "ne traduis jamais « Data Modeling »",
				"Si la description est vide ou n'apporte rien, corrige seulement l'orthographe et la casse du titre.");
		assertThat(donnees.getValue()).contains("\"descriptionProjet\":\"" + description + "\"")
				.doesNotContain("Prototype", "Entrepôt de données", "\"contenu\"");
	}

	@ParameterizedTest
	@ValueSource(strings = { "Data Modeling 2026", "Un titre beaucoup trop long pour ce projet fictif" })
	void faitCorrigerUnTitreDeProjetAvecUnNombreOuPlusDeHuitMots(String titreInvalide) throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à améliorer")).path("id").asLong();
		String titre = "Entrepôt de données";
		doReturn(json.writeValueAsString(Map.of("apres", titreInvalide)), json.writeValueAsString(Map.of("apres", titre)))
				.when(assistant).genererJsonRapide(anyString(), anyString());
		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler", Map.of(
				"chemin", "projets.0.titre", "avant", titre, "apres", titre, "consigne", "AMELIORER"));
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo(titre);
		verify(assistant).genererJsonRapide(anyString(), contains("\"correction\""));
	}

	@Test
	void refuseAmeliorerHorsDesChampsTextesDesFormulairesGuides() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à améliorer")).path("id").asLong();
		String route = "/" + id + "/ameliorations/reformuler";
		for (var champ : Map.of("profil", "J'écris des pipelines de données.", "projets.0.lien", "example.test/projet",
				"formations.0.debut", "2026", "formations.0.mention", "Bien", "certifications.0.date", "2026-05").entrySet()) {
			assertThat(probleme(candidat.envoyerCv("POST", route, Map.of("chemin", champ.getKey(),
					"avant", champ.getValue(), "apres", champ.getValue(), "consigne", "AMELIORER")), 400))
					.contains("ne peut pas être relu avec la consigne AMELIORER");
		}
		verifyNoInteractions(assistant);
	}

	@ParameterizedTest
	@CsvSource({
			"experiences.0.description, Maintenir les pipelines de données., une ou deux phrases sur le contexte, seule puce",
			"experiences.0.realisations.0, Réduit les durées de 40 %, seule puce, une ou deux phrases sur le contexte"
	})
	void envoieLaConsigneDuChampPourUneVariante(String chemin, String avant, String attendue, String autre) throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa("""
				{"apres":"Maintenir les traitements.","raison":"Formulation plus directe."}
				""");

		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				demandeReformulation(chemin, avant));
		assertThat(reponse.statusCode()).isEqualTo(200);
		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getValue()).contains(attendue, "AUTRE_VERSION : autre construction", "objet JSON")
				.doesNotContain(autre, "faits confirmés par le candidat");
		assertThat(donneesAmelioration(donnees.getValue()).path("proposition"))
				.isEqualTo(json.valueToTree(demandeReformulation(chemin, avant)));
	}

	@Test
	void conserveLesFaitsEtLesNombresConfirmesLorsDUneReformulation() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à adapter")).path("id").asLong();
		String chemin = "experiences.0.realisations.2";
		String question = "Avez-vous utilisé Google Cloud Platform chez Nova Logistique ? Si oui, pour quoi faire ?";
		String reponseCandidat = "stocké les données brutes de 73 fichiers dans le cloud";
		String apres = "Stocké les données brutes de 73 fichiers sur Google Cloud Platform.";
		repondreAvecIa(json.writeValueAsString(Map.of("apres", apres)));

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler", Map.of(
				"chemin", chemin, "avant", "", "apres", apres, "consigne", "SANS_CHIFFRE",
				"question", question, "reponse", reponseCandidat));
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").stringValue()).isEqualTo(apres);

		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getValue()).contains("faits confirmés par le candidat", "l'outil nommé dans « proposition.question »")
				.doesNotContain(question, reponseCandidat);
		JsonNode proposition = donneesAmelioration(donnees.getValue()).path("proposition");
		assertThat(proposition.path("question").stringValue()).isEqualTo(question);
		assertThat(proposition.path("reponse").stringValue()).isEqualTo(reponseCandidat);
	}

	@Test
	void refuseLesSourcesDeReformulationTropLonguesAvantToutAppelIa() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à adapter")).path("id").asLong();
		String route = "/" + id + "/ameliorations/reformuler";
		Map<String, String> demande = new HashMap<>(demandeReformulation("profil", "J'écris des pipelines de données."));
		demande.put("question", "a".repeat(301));
		assertThat(probleme(candidat.envoyerCv("POST", route, demande), 400)).contains("au plus 300 caractères");
		demande.remove("question");
		demande.put("reponse", "a".repeat(501));
		assertThat(probleme(candidat.envoyerCv("POST", route, demande), 400)).contains("au plus 500 caractères");
		verifyNoInteractions(assistant);
	}

	@Test
	void refuseLesReformulationsDontLeCheminOuLeTexteActuelNeCorrespondPas() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String route = "/" + id + "/ameliorations/reformuler";

		for (String chemin : List.of("identite.nom", "experiences.99.description", "profil")) {
			assertThat(probleme(candidat.envoyerCv("POST", route,
					demandeReformulation(chemin, "Texte périmé")), 400)).contains("introuvable ou son texte a changé");
		}
		verifyNoInteractions(assistant);
	}

	@Test
	void refuseLaRelectureEtLaReformulationSurUnCvDUnAutreCandidat() throws Exception {
		Navigateur proprietaire = connecter();
		Navigateur autre = connecter();
		long id = creerCv(proprietaire, exemple("CV privé")).path("id").asLong();
		String route = "/" + id + "/ameliorations";

		assertThat(probleme(autre.envoyerCv("POST", route, null), 404)).isEqualTo("Ce CV n'existe pas.");
		assertThat(probleme(autre.envoyerCv("POST", route + "/reformuler",
				demandeReformulation("profil", "J'écris des pipelines de données.")), 404)).isEqualTo("Ce CV n'existe pas.");
		assertThat(probleme(autre.envoyerCv("POST", route + "/integrer",
				demandeIntegration("profil", "J'écris des pipelines de données.", "Réponse")), 404)).isEqualTo("Ce CV n'existe pas.");
		verifyNoInteractions(assistant);
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void relanceLaRelectureApresUnJsonTronqueSansJournaliserSonContenu(CapturedOutput sortie) throws Exception {
		Navigateur candidat = connecter();
		long cvId = creerCv(candidat, exemple("CV fictif Alex Moreau")).path("id").asLong();
		String tronquee = "{\"propositions\":[{\"raison\":\"Texte fictif privé\"}";
		doReturn(tronquee, "{\"propositions\":[]}").when(assistant).genererJsonRapide(anyString(), anyString());

		var reponse = candidat.envoyerCv("POST", "/" + cvId + "/ameliorations", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("propositions").size()).isZero();
		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(2)).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getAllValues()).containsOnly(consignes.getValue());
		assertThat(consignes.getValue()).contains("JSON");
		assertThat(donnees.getAllValues()).containsOnly(donnees.getValue());
		assertThat(sortie.getAll()).contains("essai 1) : JSON illisible, longueur=" + tronquee.length() + " caractères")
				.containsPattern("ligne=1, colonne=[1-9][0-9]*")
				.doesNotContain("Texte fictif privé", "Nova Logistique", "Moreau");
	}

	@ParameterizedTest
	@ValueSource(strings = {"Réponse sans JSON", "{}"})
	void renvoie502QuandLesDeuxReponsesIaSontIllisibles(String reponseIa) throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String route = "/" + id + "/ameliorations";
		repondreAvecIa(reponseIa);
		String detail = "L'IA a renvoyé une réponse illisible. Réessayez.";

		assertThat(probleme(candidat.envoyerCv("POST", route, null), 502)).isEqualTo(detail);
		assertThat(probleme(candidat.envoyerCv("POST", route + "/reformuler",
				demandeReformulation("profil", "J'écris des pipelines de données.")), 502)).isEqualTo(detail);
		assertThat(probleme(candidat.envoyerCv("POST", route + "/integrer",
				demandeIntegration("profil", "J'écris des pipelines de données.", "Réponse")), 502)).isEqualTo(detail);
		verify(assistant, times(6)).genererJsonRapide(contains("JSON"), anyString());
	}

	@Test
	void refuseUneReformulationVide() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa("""
				{"apres":" ","raison":"Plus direct."}
				""");

		String detail = probleme(candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				Map.of("chemin", "profil", "avant", "J'écris des pipelines de données.",
						"apres", "Traiter [nombre] flux.", "consigne", "SANS_CHIFFRE")), 502);
		assertThat(detail).isEqualTo("L'IA n'a pas proposé de reformulation exploitable. Réessayez.");
		assertThat(probleme(candidat.envoyerCv("POST", "/" + id + "/ameliorations/integrer",
				demandeIntegration("profil", "J'écris des pipelines de données.", "Réponse")), 502)).isEqualTo(detail);
	}

	@ParameterizedTest
	@ValueSource(strings = {"Charger chaque jour [nombre] lignes.", "Charger chaque jour 999 lignes."})
	void refuseUneVersionSansChiffreQuiContientUnNombreACompleter(String texteIa) throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa(json.writeValueAsString(Map.of("apres", texteIa, "raison", "Plus direct.")));

		String detail = probleme(candidat.envoyerCv("POST", "/" + id + "/ameliorations/reformuler",
				Map.of("chemin", "profil", "avant", "J'écris des pipelines de données.",
						"apres", "Traiter [nombre] flux.", "consigne", "SANS_CHIFFRE")), 502);
		assertThat(detail).isEqualTo("L'IA n'a pas pu proposer de version sans chiffre. Réessayez.");
		verify(assistant).genererJsonRapide(anyString(), anyString());
	}

	@Test
	void exigeLeJetonCsrfPourLaRelectureEtLaReformulation() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String route = "/" + id + "/ameliorations";
		assertThat(candidat.envoyer("POST", API_CV + route, "application/json", null, false).statusCode()).isEqualTo(403);
		String corps = json.writeValueAsString(demandeReformulation("profil", "J'écris des pipelines de données."));
		assertThat(candidat.envoyer("POST", API_CV + route + "/reformuler", "application/json", corps, false).statusCode())
				.isEqualTo(403);
		String integration = json.writeValueAsString(demandeIntegration("profil", "J'écris des pipelines de données.", "Réponse"));
		assertThat(candidat.envoyer("POST", API_CV + route + "/integrer", "application/json", integration, false).statusCode())
				.isEqualTo(403);
		verifyNoInteractions(assistant);
	}

	@Test
	void proposeUnTexteAvecLeTermeExactPourUneExigenceEtCorrigeSiLeTermeManque() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String sansTerme = "Automatisé le chargement en lien avec l'équipe commerciale.";
		String valide = "Automatisé le chargement avec aisance relationnelle auprès de l'équipe commerciale.";
		doReturn(json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.1", "apres", sansTerme)),
				json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.1", "apres", valide,
						"raison", "Acceptez seulement si c'est exact.")))
				.when(assistant).genererJsonRapide(anyString(), anyString());

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence", demandeExigence(
				List.of("experiences.0.realisations.1", "experiences.0.realisations.2", "competences.0.elements")));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.valueToTree(Map.of("chemin", "experiences.0.realisations.1",
				"avant", "Automatisé le chargement", "apres", valide, "raison", "Acceptez seulement si c'est exact.")));

		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(2)).genererJsonRapide(anyString(), donnees.capture());
		// Les listes de compétences ne prouvent rien : seules les lignes d'expérience sont proposées à l'IA.
		assertThat(donnees.getAllValues().getFirst()).contains("experiences.0.realisations.2").doesNotContain("competences.0.elements")
				.contains("Vous travaillez avec aisance relationnelle auprès des métiers.");
		assertThat(donnees.getAllValues().getLast()).contains(
				"Ta réponse précédente ne respectait pas la règle : « apres » doit contenir mot pour mot l'un des termes de « exigence.termes »"
						+ " (ou, dans la langue du CV, de « exigence.variantes »). Corrige-la.");
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"{\"chemin\":\"profil\",\"apres\":\"Data engineer avec aisance relationnelle.\"}",
			"{\"chemin\":\"experiences.0.realisations.0\",\"apres\":\"[à compléter : aisance relationnelle]\"}",
			"{\"chemin\":\"experiences.0.realisations.0\",\"apres\":\"Échangé avec aisance relationnelle avec [à compléter : quelle équipe].\"}",
			// Une nouvelle réalisation qui recopie la description de l'expérience ferait doublon.
			"{\"chemin\":\"experiences.0.realisations.2\",\"apres\":\"Maintenir les pipelines de données avec aisance relationnelle.\"}",
			// Ni reprendre le chiffre d'une autre ligne : ici, l'expérience ne contient aucun « 12 ».
			"{\"chemin\":\"experiences.0.realisations.2\",\"apres\":\"Présenté avec aisance relationnelle 12 tableaux de bord.\"}",
			// Ni nier le terme, ni l'accrocher par une formule creuse : la ligne ne dirait rien de l'activité.
			"{\"chemin\":\"experiences.0.realisations.0\",\"apres\":\"Réduit les durées de 40 %, sans aisance relationnelle\"}",
			"{\"chemin\":\"experiences.0.realisations.0\",\"apres\":\"Réduit les durées de 40 % dans le cadre de l'aisance relationnelle\"}",
			"{\"chemin\":\"experiences.0.realisations.0\",\"apres\":\"Réduit les durées de 40 % grâce à l'aisance relationnelle\"}",
			// Ni dire que le terme manque, la négation venant après lui.
			"{\"chemin\":\"experiences.0.realisations.0\",\"apres\":\"Réduit les durées de 40 % ; l'aisance relationnelle ne figure pas dans cette mission\"}",
			// Le terme en mots entiers : « inaisance relationnelle » ne le contient pas.
			"{\"chemin\":\"experiences.0.realisations.0\",\"apres\":\"Réduit les durées de 40 % avec une inaisance relationnelle\"}"})
	void refuseUnePropositionHorsDestinationSansTermeIncompleteOuRecopiee(String reponseIa) throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa(reponseIa);

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence",
				demandeExigence(List.of("experiences.0.realisations.0", "experiences.0.realisations.2")));
		assertThat(reponse.statusCode()).isEqualTo(502);
		verify(assistant, times(2)).genererJsonRapide(anyString(), anyString());
	}

	@Test
	void refuseUneNouvelleLigneQuiRedisUneLigneExistanteEtAccepteLaTraductionDuTerme() throws Exception {
		Navigateur candidat = connecter();
		DemandeCv base = exemple("CV à relire");
		ContenuCv c = base.contenu();
		ContenuCv contenu = new ContenuCv(c.identite(), c.profil(), c.competences(), c.savoirEtre(), c.centresInteret(),
				List.of(new ContenuCv.Experience("Stagiaire", "Nordlys", "Paris", "2026-04", "", true, "Maintenir les pipelines de données.",
						List.of("Coordonné le réapprovisionnement de 85 magasins avec SAP et les fournisseurs", "Automatisé le chargement"))),
				c.formations(), c.projets(), c.langues(), c.certifications(), c.disponibilite(), c.titres());
		long id = creerCv(candidat, new DemandeCv(base.titre(), base.langue(), base.modele(), base.police(), base.couleur(),
				base.taille(), base.interligne(), contenu)).path("id").asLong();
		String doublon = "Coordonné le réapprovisionnement des 85 magasins avec SAP et les fournisseurs, avec aisance relationnelle";
		String traduite = "Ran weekly workshops for the sales team, drawing on interpersonal skills";
		doReturn(json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.2", "apres", doublon)),
				json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.2", "apres", traduite, "raison", "Only if accurate.")))
				.when(assistant).genererJsonRapide(anyString(), anyString());

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence", Map.of("libelle", "Aisance relationnelle",
				"termes", List.of("aisance relationnelle"), "variantes", List.of("interpersonal skills"),
				"chemins", List.of("experiences.0.realisations.0", "experiences.0.realisations.2")));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").asString()).isEqualTo(traduite);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(2)).genererJsonRapide(anyString(), donnees.capture());
		assertThat(donnees.getAllValues().getFirst()).contains("interpersonal skills");
		assertThat(donnees.getAllValues().getLast())
				.contains("ne doit pas redire une ligne existante du CV (« Coordonné le réapprovisionnement de 85 magasins avec SAP et les fournisseurs »)");
	}

	@Test
	void garderLesTermesDejaAjoutesQuandUneLigneEstReecrite() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String perdu = "Automatisé avec aisance relationnelle les échanges avec les métiers";
		String garde = "Automatisé le chargement en lien avec les métiers, avec aisance relationnelle";
		doReturn(json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.1", "apres", perdu)),
				json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.1", "apres", garde, "raison", "Si c'est exact.")))
				.when(assistant).genererJsonRapide(anyString(), anyString());
		Map<String, Object> demande = new HashMap<>(demandeExigence(List.of("experiences.0.realisations.1")));
		demande.put("aGarder", List.of("chargement"));

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence", demande);
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").asString()).isEqualTo(garde);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(2)).genererJsonRapide(anyString(), donnees.capture());
		assertThat(donnees.getAllValues().getFirst()).contains("\"aGarder\":[\"chargement\"]");
		assertThat(donnees.getAllValues().getLast()).contains("doit garder « chargement »");
	}

	@Test
	void accepteLIntituleDeLOffreAccordeAuGenreDuTitre() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		repondreAvecIa("{\"chemin\":\"identite.titre\",\"apres\":\"Développeuse Web & E-commerce\",\"raison\":\"Reprend l'offre.\"}");

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence", Map.of(
				"libelle", "Intitulé de l'offre : Développeur Web & E-commerce", "termes", List.of("Développeur Web & E-commerce"),
				"chemins", List.of("identite.titre")));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body()).path("apres").asString()).isEqualTo("Développeuse Web & E-commerce");
		verify(assistant).genererJsonRapide(contains("Accorde-le au genre du titre actuel"), anyString());
	}

	@Test
	void renforceUneExperienceDuDomaineDansSesLignesEtCiteSaPreuve() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		String apres = "Automatisé le chargement des pipelines, au service de l'ingénierie des données";
		doReturn(json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.1", "apres", apres,
						"preuve", "Conçu des pipelines de données", "raison", "Acceptez seulement si c'est exact.")),
				json.writeValueAsString(Map.of("chemin", "experiences.0.realisations.1", "apres", apres,
						"preuve", "Maintenir les pipelines  de données", "raison", "Acceptez seulement si c'est exact.")))
				.when(assistant).genererJsonRapide(anyString(), anyString());

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence", demandeDomaine(
				List.of("experiences.0.realisations.0", "experiences.0.realisations.1", "experiences.0.realisations.2", "profil")));
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(json.readTree(reponse.body())).isEqualTo(json.valueToTree(Map.of("chemin", "experiences.0.realisations.1",
				"avant", "Automatisé le chargement", "apres", apres, "raison", "Acceptez seulement si c'est exact.",
				"preuve", "Maintenir les pipelines  de données")));

		ArgumentCaptor<String> consignes = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> donnees = ArgumentCaptor.forClass(String.class);
		verify(assistant, times(2)).genererJsonRapide(consignes.capture(), donnees.capture());
		assertThat(consignes.getValue()).contains("Cette exigence est une expérience d'un domaine");
		// Ni nouvelle ligne, ni résumé : seules les lignes existantes de l'expérience peuvent nommer le domaine.
		String premiere = donnees.getAllValues().getFirst();
		assertThat(json.readTree(premiere.substring(premiere.indexOf('{'), premiere.lastIndexOf('}') + 1)).path("destinations").valueStream()
				.map(destination -> destination.path("chemin").asString()))
				.containsExactly("experiences.0.realisations.0", "experiences.0.realisations.1");
		assertThat(donnees.getValue()).contains("« preuve » doit recopier mot pour mot un passage de la même expérience");
	}

	@Test
	void neProposeRienQuandAucuneExperienceNeReleveDuDomaine() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();
		assertThat(candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence",
				demandeDomaine(List.of("profil", "experiences.0.realisations.2"))).statusCode()).isEqualTo(400);
		repondreAvecIa("{\"chemin\":\"\",\"apres\":\"\",\"preuve\":\"\",\"raison\":\"\"}");

		var reponse = candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence",
				demandeDomaine(List.of("experiences.0.realisations.0")));
		assertThat(reponse.statusCode()).isEqualTo(204);
		verify(assistant, times(1)).genererJsonRapide(anyString(), anyString());
	}

	@Test
	void refuseUneDemandeDExigenceSansDestinationValide() throws Exception {
		Navigateur candidat = connecter();
		long id = creerCv(candidat, exemple("CV à relire")).path("id").asLong();

		assertThat(candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence",
				demandeExigence(List.of("competences.0.elements", "experiences.0.realisations.9"))).statusCode()).isEqualTo(400);
		assertThat(candidat.envoyerCv("POST", "/" + id + "/ameliorations/exigence",
				Map.of("libelle", "Aisance relationnelle", "termes", List.of(), "chemins", List.of("profil"))).statusCode()).isEqualTo(400);
		verifyNoInteractions(assistant);
	}

	private static Map<String, Object> demandeDomaine(List<String> chemins) {
		return Map.of("libelle", "Expérience en ingénierie des données", "termes", List.of("ingénierie des données"),
				"chemins", chemins, "experienceDeDomaine", true);
	}

	private static Map<String, Object> demandeExigence(List<String> chemins) {
		return Map.of("libelle", "Aisance relationnelle", "termes", List.of("aisance relationnelle"),
				"conseil", "Décrivez un échange avec une équipe.",
				"contexte", "Vous travaillez avec aisance relationnelle auprès des métiers.", "chemins", chemins);
	}

	private void repondreAvecIa(String reponse) {
		doReturn(reponse).when(assistant).genererJsonRapide(anyString(), anyString());
	}

	private static Map<String, String> demandeReformulation(String chemin, String avant) {
		return Map.of("chemin", chemin, "avant", avant, "apres", "Développer des pipelines.",
				"consigne", "AUTRE_VERSION");
	}

	private static Map<String, String> demandeIntegration(String chemin, String avant, String reponse) {
		return Map.of("chemin", chemin, "avant", avant, "question", "Que souhaitez-vous préciser ?", "reponse", reponse);
	}

	@Test
	void lImportExigeUneConnexionEtUnJetonCsrf() throws Exception {
		assertThat(navigateur().importer("Alex Moreau", true).statusCode()).isEqualTo(401);
		assertThat(connecter().importer("Alex Moreau", false).statusCode()).isEqualTo(403);
	}

	@Test
	void lImportRenvoieUnProblemeEnModeFauxSansCreerDeCv() throws Exception {
		Navigateur candidat = connecter();
		HttpResponse<String> reponse = candidat.importer("Alex Moreau", true);

		assertThat(reponse.statusCode()).isEqualTo(503);
		assertThat(reponse.headers().firstValue("Content-Type")).contains("application/problem+json");
		assertThat(json.readTree(reponse.body()).path("detail").asString())
				.isEqualTo("L'import d'un CV nécessite l'assistant IA (IA_FOURNISSEUR=openai).");
		assertThat(json.readTree(candidat.envoyerCv("GET", "", null).body()).isEmpty()).isTrue();
	}

	@Test
	void lImportAppliqueLaLimiteMultipart() throws Exception {
		Navigateur candidat = connecter();
		String fichier = "a".repeat(10 * 1024 * 1024);
		assertThat(candidat.importer(fichier, true).statusCode()).isEqualTo(503); // Mode IA faux après validation du fichier.
		HttpResponse<String> reponse = candidat.importer(fichier + "a", true);

		assertThat(reponse.statusCode()).isEqualTo(400);
		assertThat(reponse.headers().firstValue("Content-Type")).contains("application/problem+json");
		assertThat(json.readTree(reponse.body()).path("detail").asString()).isEqualTo("Le fichier du CV ne doit pas dépasser 10 Mo.");
	}

	@Test
	void creeEtRelitUnCvCompletStockeEnJsonb() throws Exception {
		Navigateur candidat = connecter();
		DemandeCv demande = exemple("Data engineer");

		HttpResponse<String> creation = candidat.envoyerCv("POST", "", demande);
		assertThat(creation.statusCode()).isEqualTo(201);
		JsonNode cv = json.readTree(creation.body());
		long id = cv.path("id").asLong();
		assertThat(id).isPositive();
		assertThat(creation.headers().firstValue("Location")).contains(API_CV + "/" + id);
		assertThat(cv.size()).isEqualTo(17);
		assertThat(cv.path("ordreSections")).isEqualTo(json.valueToTree(OrdreSections.DEFAUT));
		assertThat(cv.path("titre").asString()).isEqualTo(demande.titre());
		assertThat(cv.path("langue").asString()).isEqualTo("FR");
		assertThat(cv.path("modele").asString()).isEqualTo("SOULIGNE");
		assertThat(cv.path("police").asString()).isEqualTo("LATO");
		assertThat(cv.path("couleur").asString()).isEqualTo("BORDEAUX");
		assertThat(cv.path("taille").asDouble()).isEqualTo(9.5);
		assertThat(cv.path("interligne").asString()).isEqualTo("SERRE");
		assertThat(cv.path("entete").asString()).isEqualTo("CENTRE");
		assertThat(date(cv, "dateCreation")).isEqualTo(date(cv, "dateModification"));
		assertThat(cv.path("dateAmeliorationIa").isNull()).isTrue();
		JsonNode contenu = json.valueToTree(demande.contenu());
		assertThat(cv.path("contenu")).isEqualTo(contenu);

		String type = jdbc.queryForObject("SELECT pg_typeof(contenu)::text FROM cv WHERE id = ?", String.class, id);
		String document = jdbc.queryForObject("SELECT contenu::text FROM cv WHERE id = ?", String.class, id);
		assertThat(type).isEqualTo("jsonb");
		assertThat(json.readTree(document)).isEqualTo(contenu);
		JsonNode relu = lireCv(candidat, id);
		assertThat(relu).isEqualTo(cv);
		assertThat(relu.path("contenu").path("identite").path("mobilite").asString())
				.isEqualTo("Île-de-France et télétravail");
		assertThat(listerCv(candidat)).containsExactly(cv);
	}

	@Test
	void dateLeCvAmelioreDesLaCreationEtRenseigneLeDetailEtLaListe() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV amélioré"));
		demande.put("amelioreParIa", true);

		JsonNode cree = creerCv(candidat, demande);
		assertThat(date(cree, "dateAmeliorationIa")).isEqualTo(date(cree, "dateModification"));
		assertThat(lireCv(candidat, cree.path("id").asLong())).isEqualTo(cree);
		assertThat(listerCv(candidat)).containsExactly(cree);
	}

	@Test
	void fixeLaDateALaPremiereAmeliorationEtLaConserveAuxSauvegardesSuivantes() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à améliorer"));
		demande.put("amelioreParIa", false);
		JsonNode cree = creerCv(candidat, demande);
		assertThat(cree.path("dateAmeliorationIa").isNull()).isTrue();
		long id = cree.path("id").asLong();

		demande.put("amelioreParIa", true);
		JsonNode ameliore = modifierCv(candidat, id, demande);
		Instant premiereAmelioration = date(ameliore, "dateAmeliorationIa");
		assertThat(premiereAmelioration).isEqualTo(date(ameliore, "dateModification"));
		assertThat(premiereAmelioration).isAfter(date(cree, "dateCreation"));

		JsonNode reameliore = modifierCv(candidat, id, demande);
		assertThat(date(reameliore, "dateModification")).isAfter(premiereAmelioration);
		assertThat(date(reameliore, "dateAmeliorationIa")).isEqualTo(premiereAmelioration);

		demande.remove("amelioreParIa");
		assertThat(date(modifierCv(candidat, id, demande), "dateAmeliorationIa")).isEqualTo(premiereAmelioration);

		demande.put("amelioreParIa", false);
		assertThat(date(modifierCv(candidat, id, demande), "dateAmeliorationIa")).isEqualTo(premiereAmelioration);
		assertThat(date(lireCv(candidat, id), "dateAmeliorationIa")).isEqualTo(premiereAmelioration);
	}

	@Test
	void accepteUnCvSansMobiliteEtLimiteLaLongueurDuChamp() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV sans mobilité"));
		ObjectNode identite = (ObjectNode) demande.path("contenu").path("identite");
		identite.remove("mobilite");
		JsonNode cree = creerCv(candidat, demande);
		long id = cree.path("id").asLong();
		assertThat(lireCv(candidat, id).path("contenu").path("identite").has("mobilite")).isFalse();

		identite.put("mobilite", "A".repeat(161));
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, demande), 400)).contains("160");
		assertThat(lireCv(candidat, id)).isEqualTo(cree);
	}

	@Test
	void remplaceLeCvEntierEtLeReplaceEnTeteAModification() throws Exception {
		Navigateur candidat = connecter();
		JsonNode premier = creerCv(candidat, exemple("Premier CV"));
		JsonNode second = creerCv(candidat, exemple("Second CV"));
		assertThat(listerCv(candidat)).containsExactly(second, premier);

		long id = premier.path("id").asLong();
		ObjectNode demande = ((ObjectNode) premier).deepCopy();
		demande.put("id", second.path("id").asLong());
		demande.put("dateCreation", "2000-01-01T00:00:00Z");
		demande.put("titre", "CV réécrit");
		demande.put("langue", "EN");
		demande.put("couleur", "SAPIN");
		demande.put("taille", 11.5);
		demande.put("interligne", "AERE");
		JsonNode contenu = json.valueToTree(new ContenuCv(IDENTITE, "", List.of(), List.of(), List.of(), List.of(),
				List.of(), List.of(), List.of(), List.of(), new ContenuCv.Disponibilite(false, ""), Map.of()));
		demande.set("contenu", contenu);
		HttpResponse<String> miseAJour = candidat.envoyerCv("PUT", "/" + id, demande);
		assertThat(miseAJour.statusCode()).isEqualTo(200);
		JsonNode cv = json.readTree(miseAJour.body());
		assertThat(cv.path("id").asLong()).isEqualTo(id);
		assertThat(cv.path("titre").asString()).isEqualTo("CV réécrit");
		assertThat(cv.path("langue").asString()).isEqualTo("EN");
		assertThat(cv.path("couleur").asString()).isEqualTo("SAPIN");
		assertThat(cv.path("taille").asDouble()).isEqualTo(11.5);
		assertThat(cv.path("interligne").asString()).isEqualTo("AERE");
		assertThat(cv.path("contenu")).isEqualTo(contenu);
		assertThat(date(cv, "dateCreation")).isEqualTo(date(premier, "dateCreation"));
		assertThat(date(cv, "dateModification")).isAfter(date(second, "dateModification"));
		assertThat(listerCv(candidat)).containsExactly(cv, second);

		HttpResponse<String> memeContenu = candidat.envoyerCv("PUT", "/" + id, cv);
		assertThat(memeContenu.statusCode()).isEqualTo(200);
		JsonNode relu = lireCv(candidat, id);
		assertThat(date(relu, "dateModification")).isAfter(date(cv, "dateModification"));
		assertThat(relu.path("contenu")).isEqualTo(contenu);
	}

	@Test
	void dupliquePuisSupprimeLOriginalSansAffecterLaCopie() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("Data engineer"));
		demande.put("amelioreParIa", true);
		JsonNode original = creerCv(candidat, demande);
		long id = original.path("id").asLong();
		JsonNode copie = dupliquerCv(candidat, id);
		long idCopie = copie.path("id").asLong();

		assertThat(idCopie).isNotEqualTo(id);
		assertThat(copie.path("titre").asString()).isEqualTo("Data engineer (copie)");
		for (String champ : List.of("langue", "modele", "police", "couleur", "taille", "interligne", "contenu")) {
			assertThat(copie.path(champ)).isEqualTo(original.path(champ));
		}
		assertThat(date(copie, "dateCreation")).isAfter(date(original, "dateCreation"));
		assertThat(date(copie, "dateModification")).isEqualTo(date(copie, "dateCreation"));
		assertThat(date(copie, "dateAmeliorationIa")).isEqualTo(date(original, "dateAmeliorationIa"));
		HttpResponse<String> suppression = candidat.envoyerCv("DELETE", "/" + id, null);
		assertThat(suppression.statusCode()).isEqualTo(204);
		assertThat(suppression.body()).isEmpty();
		assertThat(probleme(candidat.envoyerCv("GET", "/" + id, null), 404)).isEqualTo("Ce CV n'existe pas.");
		assertThat(lireCv(candidat, idCopie)).isEqualTo(copie);
		assertThat(listerCv(candidat)).containsExactly(copie);
	}

	@Test
	void raccourcitUnTitreDe120CaracteresSansScinderLesAccentsOuLesEmojis() throws Exception {
		Navigateur candidat = connecter();
		String prefixe = "A".repeat(110);
		Map<String, String> titres = Map.of(
				"A".repeat(120), "A".repeat(112) + " (copie)",
				prefixe + " e\u0301" + "A".repeat(7), prefixe + " (copie)",
				prefixe + "A👩🏽‍💻" + "A".repeat(5), prefixe + "A (copie)");
		for (var cas : titres.entrySet()) {
			String titre = cas.getKey();
			assertThat(titre.codePointCount(0, titre.length())).isEqualTo(120);
			JsonNode original = creerCv(candidat, exemple(titre));
			JsonNode copie = dupliquerCv(candidat, original.path("id").asLong());
			assertThat(copie.path("titre").asString()).isEqualTo(cas.getValue());
		}
	}

	@Test
	void isoleLesCvDeDeuxComptes() throws Exception {
		Navigateur alex = connecter();
		Navigateur camille = connecter();
		JsonNode cvAlex = creerCv(alex, exemple("CV Alex"));
		JsonNode cvCamille = creerCv(camille, exemple("CV Camille"));
		String routeAlex = "/" + cvAlex.path("id").asLong();

		assertThat(listerCv(alex)).containsExactly(cvAlex);
		assertThat(listerCv(camille)).containsExactly(cvCamille);
		String detail = probleme(camille.envoyerCv("GET", routeAlex, null), 404);
		assertThat(probleme(camille.envoyerCv("PUT", routeAlex, exemple("Modification étrangère")), 404)).isEqualTo(detail);
		assertThat(probleme(camille.envoyerCv("POST", routeAlex + "/copie", null), 404)).isEqualTo(detail);
		assertThat(probleme(camille.envoyerCv("DELETE", routeAlex, null), 404)).isEqualTo(detail);
		assertThat(probleme(camille.envoyerCv("GET", routeAlex + "/pdf", null), 404)).isEqualTo(detail);
		assertThat(probleme(camille.envoyerCv("GET", "/0", null), 404)).isEqualTo(detail);
		assertThat(listerCv(alex)).containsExactly(cvAlex);
		assertThat(listerCv(camille)).containsExactly(cvCamille);
	}

	@Test
	void telechargeLeCvEnPdfAvecUnNomDeFichierAscii() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV à télécharger"));
		demande.put("modele", "PROLONGE").put("police", "GELASIO");
		((ObjectNode) demande.path("contenu").path("identite")).put("prenom", "Élodie").put("nom", "Dupré");
		JsonNode cree = creerCv(candidat, demande);
		assertThat(cree.path("modele").asString()).isEqualTo("PROLONGE");
		assertThat(cree.path("police").asString()).isEqualTo("GELASIO");
		long id = cree.path("id").asLong();

		HttpResponse<byte[]> reponse = candidat.lirePdf(id);
		assertThat(reponse.statusCode()).isEqualTo(200);
		assertThat(reponse.headers().firstValue("Content-Type")).contains("application/pdf");
		assertThat(reponse.headers().firstValue("Content-Disposition"))
				.contains("attachment; filename=\"CV-Elodie-Dupre.pdf\"");
		assertThat(reponse.body()).startsWith("%PDF".getBytes(StandardCharsets.US_ASCII));
	}

	@Test
	void exigeUneSessionCandidat() throws Exception {
		Navigateur anonyme = navigateur();
		assertThat(anonyme.envoyerCv("GET", "", null).statusCode()).isEqualTo(401);
		assertThat(anonyme.envoyerCv("POST", "", exemple("CV anonyme")).statusCode()).isEqualTo(401);
	}

	@Test
	void renvoieLesErreursDeValidationEnProblemDetail() throws Exception {
		Navigateur candidat = connecter();
		assertThat(probleme(candidat.envoyerCv("POST", "", exemple("   ")), 400))
				.isEqualTo("Le titre du CV est obligatoire.");
		assertThat(probleme(candidat.envoyerCv("POST", "", exemple("A".repeat(121))), 400)).contains("120 caractères");

		ObjectNode sansNom = json.valueToTree(exemple("CV sans nom"));
		((ObjectNode) sansNom.path("contenu").path("identite")).remove("nom");
		assertThat(probleme(candidat.envoyerCv("POST", "", sansNom), 400)).isEqualTo("Le nom est obligatoire.");
		ObjectNode sansPrenom = json.valueToTree(exemple("CV sans prénom"));
		((ObjectNode) sansPrenom.path("contenu").path("identite")).put("prenom", "   ");
		assertThat(probleme(candidat.envoyerCv("POST", "", sansPrenom), 400)).isEqualTo("Le prénom est obligatoire.");

		ObjectNode champsAbsents = sansNom.deepCopy();
		champsAbsents.remove(List.of("langue", "modele", "titre"));
		assertThat(probleme(candidat.envoyerCv("POST", "", champsAbsents), 400)).isEqualTo(
				"La langue du CV est obligatoire. Le modèle du CV est obligatoire. "
						+ "Le nom est obligatoire. Le titre du CV est obligatoire.");

		ObjectNode tropDeRealisations = json.valueToTree(exemple("CV trop long"));
		ArrayNode experiences = (ArrayNode) tropDeRealisations.path("contenu").path("experiences");
		ObjectNode experience = (ObjectNode) experiences.path(0);
		experience.set("realisations", json.valueToTree(Collections.nCopies(31, "Une réalisation")));
		String detail = probleme(candidat.envoyerCv("POST", "", tropDeRealisations), 400);
		assertThat(detail).contains("30").doesNotContain("contenu.", "realisations").endsWith(".");
		experiences.add(experience.deepCopy());
		assertThat(probleme(candidat.envoyerCv("POST", "", tropDeRealisations), 400)).isEqualTo(detail);

		ObjectNode modeleInvalide = json.valueToTree(exemple("CV invalide"));
		modeleInvalide.put("modele", "INCONNU");
		assertThat(probleme(candidat.envoyerCv("POST", "", modeleInvalide), 400)).contains("modèle");
		for (double taille : new double[] {8.5, 10.25, 12.5}) {
			ObjectNode tailleInvalide = json.valueToTree(exemple("CV invalide"));
			tailleInvalide.put("taille", taille);
			assertThat(probleme(candidat.envoyerCv("POST", "", tailleInvalide), 400)).contains("taille");
		}
		ObjectNode policeInvalide = json.valueToTree(exemple("CV invalide"));
		policeInvalide.put("modele", "SEPARE").put("police", "INCONNUE");
		assertThat(probleme(candidat.envoyerCv("POST", "", policeInvalide), 400)).contains("police");
		assertThat(probleme(candidat.envoyerCv("GET", "/invalide", null), 400)).contains("identifiant du CV");
		assertThat(listerCv(candidat)).isEmpty();
	}

	@Test
	void refuseUnInterligneInvalideALaCreationEtALaModification() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("Data engineer"));
		demande.put("interligne", "DOUBLE");
		assertThat(probleme(candidat.envoyerCv("POST", "", demande), 400)).contains("interligne");
		assertThat(listerCv(candidat)).isEmpty();

		JsonNode original = creerCv(candidat, exemple("Data engineer"));
		long id = original.path("id").asLong();
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, demande), 400)).contains("interligne");
		demande.put("interligne", 0);
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, demande), 400)).contains("interligne");
		assertThat(lireCv(candidat, id)).isEqualTo(original);
	}

	@Test
	void valideLesDatesEtLesPermisSurLesEcritures() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV invalide"));
		ObjectNode contenu = (ObjectNode) demande.path("contenu");
		((ObjectNode) contenu.path("identite")).putArray("permis").add("ZZ");
		ArrayNode experiences = (ArrayNode) contenu.path("experiences");
		ObjectNode premiereExperience = (ObjectNode) experiences.path(0);
		premiereExperience.put("poste", "Stagiaire data").put("debut", "04/2026").put("fin", "Été 2026");
		experiences.add(premiereExperience.deepCopy().put("poste", "").put("debut", "").put("fin", "2026-13"));
		((ObjectNode) contenu.path("formations").path(0)).put("debut", "Septembre");
		((ObjectNode) contenu.path("projets").path(0)).put("debut", "mai 2025");
		((ObjectNode) contenu.path("certifications").path(0)).put("date", "2026-05-01");
		((ObjectNode) contenu.path("disponibilite")).put("date", "2026-02-30");
		String detail = probleme(candidat.envoyerCv("POST", "", demande), 400);
		assertThat(detail).contains("Le code du permis de conduire est invalide.",
				"Expérience \"Stagiaire data\" : la date de début \"04/2026\" n'est pas valide. Choisissez un mois et une année.",
				"Expérience \"Stagiaire data\" : la date de fin \"Été 2026\" n'est pas valide. Choisissez un mois et une année.",
				"Expérience n°2 : la date de fin \"2026-13\" n'est pas valide. Choisissez un mois et une année.",
				"Formation \"Master MIAGE\" : la date de début \"Septembre\" n'est pas valide. Choisissez un mois et une année.",
				"Projet \"Entrepôt de données\" : la date de début \"mai 2025\" n'est pas valide. Choisissez un mois et une année.",
				"Certification \"SQL\" : la date \"2026-05-01\" n'est pas valide. Choisissez un mois et une année.",
				"La date de disponibilité doit être une date valide au format AAAA-MM-JJ.");
		assertThat(listerCv(candidat)).isEmpty();

		long id = creerCv(candidat, exemple("CV valide")).path("id").asLong();
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, demande), 400)).isEqualTo(detail);
	}

	@Test
	void refuseLesPeriodesInverseesEtUnDebutDeFormationFutur() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV daté"));
		JsonNode contenu = demande.path("contenu");
		ObjectNode experience = (ObjectNode) contenu.path("experiences").path(0);
		ObjectNode formation = (ObjectNode) contenu.path("formations").path(0);
		ObjectNode projet = (ObjectNode) contenu.path("projets").path(0);
		projet.put("debut", "2025-06").put("fin", "2025-05").put("enCours", false);
		YearMonth courant = YearMonth.now(ZoneId.of("Europe/Paris"));
		formation.put("debut", courant.plusMonths(1).toString()).put("fin", courant.plusYears(1).toString());
		experience.put("debut", "2025-12").put("fin", "2025-11").put("enCours", false);
		String detail = probleme(candidat.envoyerCv("POST", "", demande), 400);
		assertThat(detail).contains(DatesCv.MESSAGE_ORDRE, DatesCv.MESSAGE_FORMATION_FUTURE);
		assertThat(listerCv(candidat)).isEmpty();

		formation.put("debut", courant.toString());
		experience.put("fin", "2025"); // Une année seule peut couvrir le mois de début.
		projet.put("fin", "2025-06");
		JsonNode original = creerCv(candidat, demande);
		long id = original.path("id").asLong();
		formation.put("fin", courant.minusMonths(1).toString());
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, demande), 400)).contains(DatesCv.MESSAGE_ORDRE);
		assertThat(lireCv(candidat, id)).isEqualTo(original);

		formation.put("fin", courant.plusYears(1).toString());
		projet.put("fin", "2025-05");
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, demande), 400)).isEqualTo(DatesCv.MESSAGE_ORDRE);
	}

	@Test
	void relitUnAncienCvSansModifierSonJsonb() throws Exception {
		Navigateur candidat = connecter();
		Long candidatId = utilisateurs.findByEmail(emails.getFirst()).orElseThrow().getId();
		String ancien = """
				{
				  "identite": {"nom": "Alex Moreau", "lien": "github.com/alex", "profil": "Ancien profil"},
				  "experiences": [{"poste": "Stage", "debut": "04/2026", "fin": "7/2026", "realisations": ["Un résultat"]}],
				  "formations": [{"diplome": "Master MIAGE", "ecole": "Paris Nanterre", "debut": "2025", "fin": "Été 2026"}],
				  "competences": [], "langues": []
				}
				""";
		long id = jdbc.queryForObject("""
				INSERT INTO cv (utilisateur_id, titre, langue, modele, police, contenu, date_creation, date_modification)
				VALUES (?, 'CV historique', 'FR', 'CLASSIQUE', 'SOURCE_SERIF_4', CAST(? AS jsonb), now(), now())
				RETURNING id
				""", Long.class, candidatId, ancien);

		JsonNode cv = lireCv(candidat, id);
		assertThat(listerCv(candidat)).containsExactly(cv);
		assertThat(cv.path("police").asString()).isEqualTo("SOURCE_SERIF_4");
		assertThat(cv.path("couleur").asString()).isEqualTo("NOIR");
		assertThat(cv.path("taille").asDouble()).isEqualTo(10);
		assertThat(cv.path("interligne").asString()).isEqualTo("NORMAL");
		JsonNode contenu = cv.path("contenu");
		JsonNode identite = contenu.path("identite");
		assertThat(identite.path("nom").asString()).isEqualTo("Alex Moreau");
		assertThat(identite.path("prenom").asString()).isEmpty();
		assertThat(identite.has("mobilite")).isFalse();
		assertThat(contenu.path("titres")).isEqualTo(json.createObjectNode()); // CV d'avant les titres choisis
		assertThat(identite.path("permis").isArray()).isTrue();
		assertThat(identite.path("liens").path(0)).isEqualTo(json.readTree("""
				{"libelle":"Lien","url":"github.com/alex"}
				"""));
		assertThat(identite.has("lien") || identite.has("profil")).isFalse();
		assertThat(contenu.path("profil").asString()).isEqualTo("Ancien profil");
		JsonNode experience = contenu.path("experiences").path(0);
		assertThat(experience.path("debut").asString()).isEqualTo("2026-04");
		assertThat(experience.path("fin").asString()).isEqualTo("2026-07");
		assertThat(experience.path("enCours").asBoolean()).isFalse();
		assertThat(experience.path("description").asString()).isEmpty();
		assertThat(contenu.path("formations").path(0).path("etablissement").asString()).isEqualTo("Paris Nanterre");
		assertThat(contenu.path("formations").path(0).path("fin").asString()).isEqualTo("Été 2026");
		assertThat(contenu.path("formations").path(0).path("points").isArray()).isTrue();
		assertThat(contenu.path("formations").path(0).path("points")).isEmpty();
		assertThat(contenu.path("disponibilite")).isEqualTo(json.readTree("""
				{"immediate":false,"date":""}
				"""));
		for (String champ : List.of("savoirEtre", "centresInteret", "projets", "certifications")) {
			assertThat(contenu.path(champ).isArray()).isTrue();
			assertThat(contenu.path(champ)).isEmpty();
		}
		assertThat(dupliquerCv(candidat, id).path("contenu")).isEqualTo(contenu);
		HttpResponse<byte[]> export = candidat.lirePdf(id);
		assertThat(export.statusCode()).isEqualTo(200);
		try (var document = Loader.loadPDF(export.body())) {
			assertThat(new PDFTextStripper().getText(document)).containsIgnoringCase("Alex Moreau").contains("Ancien profil",
					"avr. 2026 – juil. 2026", "2025 – Été 2026");
		}
		((ObjectNode) identite).put("prenom", "Alex").put("nom", "Moreau");
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, cv), 400)).isEqualTo(
				"Formation \"Master MIAGE\" : la date de fin \"Été 2026\" n'est pas valide. Choisissez un mois et une année.");
		String resteEnBase = jdbc.queryForObject("SELECT contenu::text FROM cv WHERE id = ?", String.class, id);
		assertThat(json.readTree(resteEnBase)).isEqualTo(json.readTree(ancien));
	}

	@Test
	void enregistreLeCodePostal() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV avec code postal"));
		((ObjectNode) demande.path("contenu").path("identite")).put("codePostal", "92800");
		JsonNode cv = creerCv(candidat, demande);
		assertThat(cv.path("contenu").path("identite").path("codePostal").asString()).isEqualTo("92800");
	}

	@Test
	void enregistreLesTitresChoisisEtRefuseUneSectionInconnue() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV aux titres choisis"));
		((ObjectNode) demande.path("contenu")).putObject("titres").put("experiences", "Expérience professionnelle");
		JsonNode cv = creerCv(candidat, demande);
		assertThat(cv.path("contenu").path("titres").path("experiences").asString()).isEqualTo("Expérience professionnelle");

		((ObjectNode) demande.path("contenu")).putObject("titres").put("savoirEtre", "Qualités");
		assertThat(probleme(candidat.envoyerCv("POST", "", demande), 400)).contains("Section du CV inconnue.");
		((ObjectNode) demande.path("contenu")).putObject("titres").put("experiences", "x".repeat(81));
		assertThat(candidat.envoyerCv("POST", "", demande).statusCode()).isEqualTo(400);
	}

	@Test
	void enregistreLOrdreDesSectionsLeGardeSansReglageEtLeCopie() throws Exception {
		Navigateur candidat = connecter();
		ObjectNode demande = json.valueToTree(exemple("CV réordonné"));
		demande.putArray("ordreSections").add("formations").add("experiences").add("formations");
		JsonNode cv = creerCv(candidat, demande);
		long id = cv.path("id").asLong();
		JsonNode ordre = json.valueToTree(List.of("formations", "experiences", "competences", "projets", "certifications",
				"langues", "centresInteret"));
		assertThat(cv.path("ordreSections")).isEqualTo(ordre);

		// Sans ordre dans la demande (l'atelier n'envoie pas ce réglage), le CV garde le sien.
		ObjectNode sansOrdre = ((ObjectNode) cv).deepCopy();
		sansOrdre.remove("ordreSections");
		assertThat(candidat.envoyerCv("PUT", "/" + id, sansOrdre).statusCode()).isEqualTo(200);
		assertThat(lireCv(candidat, id).path("ordreSections")).isEqualTo(ordre);
		assertThat(dupliquerCv(candidat, id).path("ordreSections")).isEqualTo(ordre);

		// Le profil reste en tête : il ne fait pas partie de l'ordre.
		ObjectNode avecProfil = ((ObjectNode) cv).deepCopy();
		avecProfil.putArray("ordreSections").add("profil");
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, avecProfil), 400)).contains("Section du CV inconnue.");

		// Un CV enregistré avant ce réglage a l'ordre par défaut.
		jdbc.update("UPDATE cv SET ordre_sections = NULL WHERE id = ?", id);
		assertThat(lireCv(candidat, id).path("ordreSections")).isEqualTo(json.valueToTree(OrdreSections.DEFAUT));
	}

	@Test
	void enregistreLEnTeteLeGardeSansReglageEtLeCopie() throws Exception {
		Navigateur candidat = connecter();
		JsonNode cv = creerCv(candidat, exemple("CV en deux parties"));
		long id = cv.path("id").asLong();
		assertThat(cv.path("entete").asString()).isEqualTo("CENTRE");

		ObjectNode deuxParties = ((ObjectNode) cv).deepCopy().put("entete", "DEUX_PARTIES");
		assertThat(candidat.envoyerCv("PUT", "/" + id, deuxParties).statusCode()).isEqualTo(200);
		// Sans en-tête dans la demande, le CV garde le sien, comme pour l'ordre des sections.
		ObjectNode sansEntete = ((ObjectNode) cv).deepCopy();
		sansEntete.remove("entete");
		assertThat(candidat.envoyerCv("PUT", "/" + id, sansEntete).statusCode()).isEqualTo(200);
		assertThat(lireCv(candidat, id).path("entete").asString()).isEqualTo("DEUX_PARTIES");
		assertThat(dupliquerCv(candidat, id).path("entete").asString()).isEqualTo("DEUX_PARTIES");

		deuxParties.put("entete", "GAUCHE");
		assertThat(probleme(candidat.envoyerCv("PUT", "/" + id, deuxParties), 400)).contains("en-tête");
		assertThat(lireCv(candidat, id).path("entete").asString()).isEqualTo("DEUX_PARTIES");
	}

	@Test
	void enregistreLaPhotoLaDonneAuxCopiesEtLaRetire() throws Exception {
		Navigateur candidat = connecter();
		JsonNode cv = creerCv(candidat, exemple("CV avec photo"));
		long id = cv.path("id").asLong();
		assertThat(cv.path("photo").isNull()).isTrue();
		ObjectNode avecPhoto = ((ObjectNode) cv).deepCopy().put("entete", "PHOTO_GAUCHE");
		assertThat(candidat.envoyerCv("PUT", "/" + id, avecPhoto).statusCode()).isEqualTo(200);

		byte[] image = jpeg(400, 400);
		HttpResponse<String> envoi = candidat.envoyerPhoto(id, image, "image/jpeg");
		assertThat(envoi.statusCode()).isEqualTo(200);
		String adresse = json.readTree(envoi.body()).path("photo").asString();
		assertThat(adresse).matches(API_CV + "/" + id + "/photo\\?v=\\d+");
		assertThat(lireCv(candidat, id).path("photo").asString()).isEqualTo(adresse);
		HttpResponse<byte[]> lue = candidat.lire(adresse);
		assertThat(lue.statusCode()).isEqualTo(200);
		assertThat(lue.headers().firstValue("Content-Type")).hasValue("image/jpeg");
		assertThat(lue.body()).isEqualTo(image);
		// La photo n'est qu'à son candidat.
		assertThat(connecter().lire(adresse).statusCode()).isEqualTo(404);

		// Une copie reprend la photo, qui reste la sienne quand l'originale est retirée.
		JsonNode copie = dupliquerCv(candidat, id);
		assertThat(copie.path("entete").asString()).isEqualTo("PHOTO_GAUCHE");
		String adresseCopie = copie.path("photo").asString();
		assertThat(adresseCopie).startsWith(API_CV + "/" + copie.path("id").asLong() + "/photo?v=");

		// Ce qui n'est pas une image JPEG est refusé ; la photo ne change pas.
		assertThat(probleme(candidat.envoyerPhoto(id, "pas une image".getBytes(StandardCharsets.UTF_8), "image/jpeg"), 400))
				.contains("JPEG");
		assertThat(probleme(candidat.envoyerPhoto(id, png(), "image/png"), 400)).contains("JPEG");
		assertThat(probleme(candidat.envoyerPhoto(id, jpeg(1200, 300), "image/jpeg"), 400)).contains("1000 pixels");
		assertThat(lireCv(candidat, id).path("photo").asString()).isEqualTo(adresse);

		HttpResponse<String> retrait = candidat.envoyer("DELETE", API_CV + "/" + id + "/photo", null, null);
		assertThat(retrait.statusCode()).isEqualTo(200);
		assertThat(json.readTree(retrait.body()).path("photo").isNull()).isTrue();
		assertThat(candidat.lire(adresse).statusCode()).isEqualTo(404);
		assertThat(candidat.lire(adresseCopie).body()).isEqualTo(image);
		// Un CV avec photo se supprime avec elle.
		assertThat(candidat.envoyerCv("DELETE", "/" + copie.path("id").asLong(), null).statusCode()).isEqualTo(204);
	}

	private static byte[] jpeg(int largeur, int hauteur) throws Exception {
		return image(new java.awt.image.BufferedImage(largeur, hauteur, java.awt.image.BufferedImage.TYPE_INT_RGB), "jpg");
	}

	private static byte[] png() throws Exception {
		return image(new java.awt.image.BufferedImage(40, 40, java.awt.image.BufferedImage.TYPE_INT_RGB), "png");
	}

	private static byte[] image(java.awt.image.BufferedImage image, String format) throws Exception {
		var sortie = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(image, format, sortie);
		return sortie.toByteArray();
	}

	@Test
	void appliqueLesReglagesParDefautALaCreationEtALaModification() throws Exception {
		Navigateur candidat = connecter();
		Map<ModeleCv, List<String>> reglages = Map.of(
				ModeleCv.CLASSIQUE, List.of("TINOS", "NOIR"),
				ModeleCv.SOULIGNE, List.of("TINOS", "BLEU"),
				ModeleCv.SEPARE, List.of("TINOS", "BLEU"),
				ModeleCv.PROLONGE, List.of("TINOS", "BLEU"),
				ModeleCv.CENTRE_SOULIGNE, List.of("TINOS", "BLEU"),
				ModeleCv.CENTRE_SEPARE, List.of("TINOS", "BLEU"));
		for (var choix : reglages.entrySet()) {
			ObjectNode demande = json.valueToTree(exemple("CV avec réglages par défaut"));
			demande.put("modele", choix.getKey().name());
			demande.remove(List.of("police", "couleur", "taille", "interligne"));
			JsonNode cv = creerCv(candidat, demande);
			assertThat(List.of(cv.path("police").asString(), cv.path("couleur").asString())).isEqualTo(choix.getValue());
			assertThat(cv.path("taille").asDouble()).isEqualTo(10);
			assertThat(cv.path("interligne").asString()).isEqualTo("NORMAL");
		}

		JsonNode cv = creerCv(candidat, exemple("CV avec police"));
		long id = cv.path("id").asLong();
		ObjectNode demande = ((ObjectNode) cv).deepCopy();
		demande.put("modele", "CLASSIQUE");
		demande.remove(List.of("police", "couleur", "taille", "interligne"));
		assertThat(candidat.envoyerCv("PUT", "/" + id, demande).statusCode()).isEqualTo(200);
		JsonNode relu = lireCv(candidat, id);
		assertThat(relu.path("police").asString()).isEqualTo("TINOS");
		assertThat(relu.path("couleur").asString()).isEqualTo("NOIR");
		assertThat(relu.path("taille").asDouble()).isEqualTo(10);
		assertThat(relu.path("interligne").asString()).isEqualTo("NORMAL");
	}

	private static DemandeCv exemple(String titre) {
		ContenuCv contenu = new ContenuCv(IDENTITE, "J'écris des pipelines de données.",
				List.of(new ContenuCv.GroupeCompetences("Langages", List.of("SQL", "Python"))),
				List.of("Rigueur"), List.of("Randonnée"),
				List.of(new ContenuCv.Experience("Stagiaire", "Nordlys", "Paris", "2026-04", "", true,
						"Maintenir les pipelines de données.",
						List.of("Réduit les durées de 40 %", "Automatisé le chargement"))),
				List.of(new ContenuCv.Formation("Master MIAGE", "Paris Nanterre", "", "Bien", "2026", "2027", false, "",
						List.of(new ContenuCv.PointFormation("Spécialisation", "ingénierie des données")))),
				List.of(new ContenuCv.Projet("Entrepôt de données", "example.test/projet", "2025", "", true, "Prototype")),
				List.of(new ContenuCv.Langue("Anglais", "C1")),
				List.of(new ContenuCv.Certification("SQL", "Exemple", "2026-05", "https://example.test/certification")),
				new ContenuCv.Disponibilite(false, "2026-12-01"), Map.of());
		return new DemandeCv(titre, LangueCv.FR, ModeleCv.SOULIGNE, PoliceCv.LATO, CouleurCv.BORDEAUX, new TailleCv(9.5),
				InterligneCv.SERRE, contenu);
	}

	private static Instant date(JsonNode cv, String champ) {
		return Instant.parse(cv.path(champ).asString());
	}

	private JsonNode creerCv(Navigateur candidat, Object demande) throws Exception {
		HttpResponse<String> reponse = candidat.envoyerCv("POST", "", demande);
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(201);
		return json.readTree(reponse.body());
	}

	private JsonNode donneesAmelioration(String demande) {
		assertThat(demande).startsWith("<cv>\n").endsWith("\n</cv>");
		return json.readTree(demande.substring("<cv>\n".length(), demande.length() - "\n</cv>".length()));
	}

	private JsonNode modifierCv(Navigateur candidat, long id, Object demande) throws Exception {
		HttpResponse<String> reponse = candidat.envoyerCv("PUT", "/" + id, demande);
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
		return json.readTree(reponse.body());
	}

	private JsonNode dupliquerCv(Navigateur candidat, long id) throws Exception {
		HttpResponse<String> reponse = candidat.envoyerCv("POST", "/" + id + "/copie", null);
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(201);
		return json.readTree(reponse.body());
	}

	private JsonNode lireCv(Navigateur candidat, long id) throws Exception {
		HttpResponse<String> reponse = candidat.envoyerCv("GET", "/" + id, null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		return json.readTree(reponse.body());
	}

	private JsonNode listerCv(Navigateur candidat) throws Exception {
		HttpResponse<String> reponse = candidat.envoyerCv("GET", "", null);
		assertThat(reponse.statusCode()).isEqualTo(200);
		return json.readTree(reponse.body());
	}

	private String probleme(HttpResponse<String> reponse, int statut) {
		assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(statut);
		assertThat(reponse.headers().firstValue("Content-Type")).hasValueSatisfying(
				type -> assertThat(type).startsWith("application/problem+json"));
		JsonNode probleme = json.readTree(reponse.body());
		assertThat(probleme.path("status").asInt()).isEqualTo(statut);
		String detail = probleme.path("detail").asString();
		assertThat(detail).isNotBlank();
		return detail;
	}

	private Navigateur connecter() throws Exception {
		Navigateur navigateur = navigateur();
		String email = "candidat-cv-" + UUID.randomUUID() + "@example.test";
		String motDePasse = UUID.randomUUID().toString();
		emails.add(email);
		String inscription = json.writeValueAsString(Map.of(
				"prenom", "Alex", "nom", "Moreau", "email", email, "motDePasse", motDePasse));
		assertThat(navigateur.envoyer("POST", API_AUTH + "/inscription", "application/json", inscription).statusCode())
				.isEqualTo(201);

		String connexion = "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8) + "&motDePasse=" + motDePasse;
		assertThat(navigateur.envoyer("POST", API_AUTH + "/connexion", "application/x-www-form-urlencoded", connexion)
				.statusCode()).isEqualTo(200);
		return navigateur;
	}

	private Navigateur navigateur() {
		Navigateur navigateur = new Navigateur();
		navigateurs.add(navigateur);
		return navigateur;
	}

	private class Navigateur implements AutoCloseable {

		private final CookieManager cookies = new CookieManager();
		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		HttpResponse<byte[]> lirePdf(long id) throws Exception {
			return client.send(requete(API_CV + "/" + id + "/pdf").build(), HttpResponse.BodyHandlers.ofByteArray());
		}

		HttpResponse<String> envoyerCv(String methode, String route, Object corps) throws Exception {
			return envoyer(methode, API_CV + route, "application/json", corps == null ? null : json.writeValueAsString(corps));
		}

		HttpResponse<String> importer(String fichier, boolean avecCsrf) throws Exception {
			String separateur = UUID.randomUUID().toString();
			String corps = "--" + separateur + "\r\n"
					+ "Content-Disposition: form-data; name=\"fichier\"; filename=\"cv.txt\"\r\n"
					+ "Content-Type: text/plain\r\n\r\n" + fichier + "\r\n--" + separateur + "--\r\n";
			HttpRequest.Builder requete = requete(API_CV + "/import")
					.header("Content-Type", "multipart/form-data; boundary=" + separateur)
					.POST(HttpRequest.BodyPublishers.ofString(corps));
			if (avecCsrf) {
				requete.header("X-XSRF-TOKEN", obtenirJetonCsrf());
			}
			return client.send(requete.build(), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<String> envoyerPhoto(long id, byte[] image, String type) throws Exception {
			String separateur = UUID.randomUUID().toString();
			byte[] debut = ("--" + separateur + "\r\n"
					+ "Content-Disposition: form-data; name=\"photo\"; filename=\"photo.jpg\"\r\n"
					+ "Content-Type: " + type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8);
			byte[] fin = ("\r\n--" + separateur + "--\r\n").getBytes(StandardCharsets.UTF_8);
			HttpRequest requete = requete(API_CV + "/" + id + "/photo")
					.header("Content-Type", "multipart/form-data; boundary=" + separateur)
					.header("X-XSRF-TOKEN", obtenirJetonCsrf())
					.POST(HttpRequest.BodyPublishers.ofByteArrays(List.of(debut, image, fin))).build();
			return client.send(requete, HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<byte[]> lire(String route) throws Exception {
			return client.send(requete(route).build(), HttpResponse.BodyHandlers.ofByteArray());
		}

		HttpResponse<String> envoyer(String methode, String route, String type, String corps) throws Exception {
			return envoyer(methode, route, type, corps, !methode.equals("GET"));
		}

		HttpResponse<String> envoyer(String methode, String route, String type, String corps, boolean avecCsrf) throws Exception {
			HttpRequest.Builder requete = requete(route).method(methode, corps == null
					? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corps));
			if (corps != null) {
				requete.header("Content-Type", type);
			}
			if (avecCsrf) {
				requete.header("X-XSRF-TOKEN", obtenirJetonCsrf());
			}
			return client.send(requete.build(), HttpResponse.BodyHandlers.ofString());
		}

		private String obtenirJetonCsrf() throws Exception {
			assertThat(client.send(requete(API_AUTH + "/csrf").build(), HttpResponse.BodyHandlers.discarding()).statusCode())
					.isEqualTo(204);
			return cookies.getCookieStore().getCookies().stream()
					.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
					.map(HttpCookie::getValue).findFirst().orElseThrow();
		}

		private HttpRequest.Builder requete(String route) {
			return HttpRequest.newBuilder(URI.create("http://localhost:" + port + route))
					.header("Accept-Language", "fr").timeout(Duration.ofSeconds(10));
		}

		@Override
		public void close() {
			client.close();
		}
	}
}
