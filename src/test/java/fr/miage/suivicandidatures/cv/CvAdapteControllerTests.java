package fr.miage.suivicandidatures.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import fr.miage.suivicandidatures.commun.UtilisateurRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CvAdapteControllerTests {

	private static final String CV = """
			{"titre":"Mon CV data","langue":"FR","modele":"MODERNE","contenu":{
			  "identite":{"prenom":"Alex","nom":"Moreau","titre":"Data engineer","email":"alex@example.test",
			    "telephone":"0600000000","permis":[],"liens":[]},
			  "profil":"Pipelines de données","competences":[],"savoirEtre":[],"centresInteret":[],"formations":[],
			  "projets":[],"langues":[],"certifications":[],"experiences":[],"disponibilite":{"immediate":true}}}
			""";

	private final List<String> emails = new ArrayList<>();

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private UtilisateurRepository utilisateurs;

	@AfterEach
	void supprimerDonnees() {
		emails.forEach(email -> utilisateurs.findByEmail(email).ifPresent(utilisateurs::delete));
	}

	@Test
	void copieLeCvDeBaseUneSeuleFoisEtLaisseLeCvDeBaseIntact() throws Exception {
		MockHttpSession candidat = connecter();
		long base = creerCv(candidat);
		long candidature = creerCandidature(candidat, "Carrefour");
		String adresse = "/api/v1/candidatures/" + candidature + "/cv";

		mvc.perform(get(adresse).session(candidat)).andExpect(status().isNoContent());
		JsonNode copie = lire(adapter(candidat, adresse, base).andExpect(status().isCreated()));
		assertThat(copie.path("id").asLong()).isNotEqualTo(base);
		assertThat(copie.path("titre").asString()).isEqualTo("Mon CV data — Carrefour");
		assertThat(copie.path("candidatureId").asLong()).isEqualTo(candidature);
		assertThat(copie.path("cvOrigineId").asLong()).isEqualTo(base);
		assertThat(copie.path("contenu").path("profil").asString()).isEqualTo("Pipelines de données");

		JsonNode encore = lire(adapter(candidat, adresse, base).andExpect(status().isOk()));
		assertThat(encore.path("id").asLong()).isEqualTo(copie.path("id").asLong());
		assertThat(lire(mvc.perform(get(adresse).session(candidat)).andExpect(status().isOk())).path("id").asLong())
				.isEqualTo(copie.path("id").asLong());

		mvc.perform(put("/api/v1/cv/{id}", copie.path("id").asLong()).session(candidat).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(CV.replace("Pipelines de données", "Pipelines Spark")))
				.andExpect(status().isOk());
		JsonNode cvDeBase = lire(mvc.perform(get("/api/v1/cv/{id}", base).session(candidat)).andExpect(status().isOk()));
		assertThat(cvDeBase.path("contenu").path("profil").asString()).isEqualTo("Pipelines de données");
		assertThat(cvDeBase.path("candidatureId").isNull()).isTrue();
		JsonNode modifiee = lire(mvc.perform(get(adresse).session(candidat)).andExpect(status().isOk()));
		assertThat(modifiee.path("candidatureId").asLong()).as("l'enregistrement garde le lien").isEqualTo(candidature);
	}

	@Test
	void supprimerLaCandidatureGardeLaCopieCommeUnCvOrdinaire() throws Exception {
		MockHttpSession candidat = connecter();
		long base = creerCv(candidat);
		long candidature = creerCandidature(candidat, "Nova");
		long copie = lire(adapter(candidat, "/api/v1/candidatures/" + candidature + "/cv", base)).path("id").asLong();

		mvc.perform(delete("/api/v1/candidatures/{id}", candidature).session(candidat).with(csrf()))
				.andExpect(status().is2xxSuccessful());

		JsonNode cv = lire(mvc.perform(get("/api/v1/cv/{id}", copie).session(candidat)).andExpect(status().isOk()));
		assertThat(cv.path("candidatureId").isNull()).isTrue();
		assertThat(cv.path("cvOrigineId").asLong()).isEqualTo(base);
	}

	@Test
	void neDonneNiLaCandidatureNiLeCvDUnAutreCandidat() throws Exception {
		MockHttpSession alex = connecter();
		long cvAlex = creerCv(alex);
		long candidatureAlex = creerCandidature(alex, "Nova");
		MockHttpSession autre = connecter();
		long candidatureAutre = creerCandidature(autre, "Nova");

		mvc.perform(get("/api/v1/candidatures/{id}/cv", candidatureAlex).session(autre)).andExpect(status().isNotFound());
		adapter(autre, "/api/v1/candidatures/" + candidatureAlex + "/cv", cvAlex).andExpect(status().isNotFound());
		adapter(autre, "/api/v1/candidatures/" + candidatureAutre + "/cv", cvAlex).andExpect(status().isNotFound());
		mvc.perform(put("/api/v1/candidatures/{id}/cv", candidatureAutre).session(autre).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
	}

	private ResultActions adapter(MockHttpSession candidat, String adresse, long cvId) throws Exception {
		return mvc.perform(put(adresse).session(candidat).with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"cvId\":" + cvId + "}"));
	}

	private long creerCv(MockHttpSession candidat) throws Exception {
		return lire(mvc.perform(post("/api/v1/cv").session(candidat).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content(CV)).andExpect(status().isCreated())).path("id").asLong();
	}

	private long creerCandidature(MockHttpSession candidat, String entreprise) throws Exception {
		return lire(mvc.perform(post("/api/v1/candidatures").session(candidat).with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("intitule", "Data engineer", "entreprise", entreprise))))
				.andExpect(status().isCreated())).path("id").asLong();
	}

	private MockHttpSession connecter() throws Exception {
		String email = UUID.randomUUID() + "@example.test";
		String motDePasse = UUID.randomUUID().toString();
		emails.add(email);
		mvc.perform(post("/api/v1/auth/inscription").with(csrf()).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("prenom", "Alex", "nom", "Moreau", "email", email,
						"motDePasse", motDePasse)))).andExpect(status().isCreated());
		return (MockHttpSession) mvc.perform(post("/api/v1/auth/connexion").with(csrf())
				.param("email", email).param("motDePasse", motDePasse)).andExpect(status().isOk())
				.andReturn().getRequest().getSession(false);
	}

	private JsonNode lire(ResultActions resultat) throws Exception {
		return json.readTree(resultat.andReturn().getResponse().getContentAsString());
	}
}
