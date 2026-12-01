package fr.miage.suivicandidatures.commun.ia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(OutputCaptureExtension.class)
class AssistantIaOpenAiTest {

	private static final String URL = "https://assistant.example.test";
	private static final String CHAT_COMPLETIONS = URL + "/v1/chat/completions";
	private static final String CLE_FICTIVE = "cle-fictive";

	private final RestClient.Builder constructeur = RestClient.builder();
	private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(constructeur).build();

	@AfterEach
	void verifierLesRequetes() {
		serveur.verify();
	}

	@Test
	void envoieLesDeuxMessagesEtRenvoieLeTexteSansUsage(CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + CLE_FICTIVE))
				.andExpect(content().contentType(MediaType.APPLICATION_JSON))
				.andExpect(content().json("""
						{
						  "model": "gpt-6-luna",
						  "messages": [
						    {"role": "system", "content": "Réponds en français."},
						    {"role": "user", "content": "Propose une question SQL."}
						  ]
						}
						""", JsonCompareMode.STRICT))
				.andRespond(withSuccess("""
						{"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"À quoi sert GROUP BY ?"}}]}
						""", MediaType.APPLICATION_JSON));

		assertThat(assistant(CLE_FICTIVE).generer("Réponds en français.", "Propose une question SQL."))
				.isEqualTo("À quoi sert GROUP BY ?");
		assertThat(sortie.getAll()).doesNotContain("IA OpenAI", "finish_reason");
	}

	@Test
	void demandeUnObjetJsonUniquementQuandLeModeEstActive() {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andExpect(content().json("""
						{
						  "model": "gpt-6-luna",
						  "messages": [
						    {"role":"system","content":"Réponds en JSON."},
						    {"role":"user","content":"Donne un exemple."}
						  ],
						  "response_format":{"type":"json_object"}
						}
						""", JsonCompareMode.STRICT))
				.andRespond(withSuccess("""
						{"choices":[{"message":{"content":"{}"}}]}
						""", MediaType.APPLICATION_JSON));

		assertThat(assistant(CLE_FICTIVE).genererJson("Réponds en JSON.", "Donne un exemple.")).isEqualTo("{}");
	}

	@Test
	void reduitLeRaisonnementUniquementEnModeRapide() {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andExpect(content().json("""
						{
						  "model": "gpt-6-luna",
						  "messages": [
						    {"role":"system","content":"Réponds en JSON."},
						    {"role":"user","content":"Donne un exemple."}
						  ],
						  "response_format":{"type":"json_object"},
						  "reasoning_effort":"low"
						}
						""", JsonCompareMode.STRICT))
				.andRespond(withSuccess("""
						{"choices":[{"message":{"content":"{}"}}]}
						""", MediaType.APPLICATION_JSON));

		assertThat(assistant(CLE_FICTIVE).genererJsonRapide("Réponds en JSON.", "Donne un exemple.")).isEqualTo("{}");
	}

	@Test
	void journaliseUniquementLeMotifDeFinReconnuEtLaLongueur(CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS)).andRespond(withSuccess("""
				{"choices":[{"finish_reason":"length","message":{"content":"Texte fictif privé"}}]}
				""", MediaType.APPLICATION_JSON));
		serveur.expect(requestTo(CHAT_COMPLETIONS)).andRespond(withSuccess("""
				{"choices":[{"finish_reason":"Motif libre fictif privé","message":{"content":"Autre texte privé"}}]}
				""", MediaType.APPLICATION_JSON));
		var assistant = assistant(CLE_FICTIVE);
		assistant.genererJson("Réponds en JSON.", "CV fictif Alex Moreau, offre Nova Logistique.");
		assistant.genererJson("Réponds en JSON.", "CV fictif Alex Moreau, offre Nova Logistique.");

		assertThat(sortie.getAll()).contains("finish_reason=length, longueur de réponse=" + "Texte fictif privé".length(),
				"finish_reason=inconnu, longueur de réponse=" + "Autre texte privé".length())
				.doesNotContain("Alex Moreau", "Nova Logistique", "Texte fictif privé", "Autre texte privé", "Motif libre fictif privé");
	}

	@Test
	void journaliseLaConsommationSansLeContenuNiLaCle(CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andRespond(withSuccess("""
						{
						  "choices": [{"message": {"content": "Réponse privée"}}],
						  "usage": {
						    "prompt_tokens": 1734,
						    "prompt_tokens_details": {"cached_tokens": 1024},
						    "completion_tokens": 812,
						    "total_tokens": 2546
						  }
						}
						""", MediaType.APPLICATION_JSON));

		assertThat(assistant(CLE_FICTIVE).generer("Consignes privées", "CV privé")).isEqualTo("Réponse privée");
		assertThat(sortie.getAll())
				.containsOnlyOnce("IA OpenAI gpt-6-luna : 1734 tokens envoyés (dont 1024 en cache), 812 reçus, 2546 au total")
				.doesNotContain("Consignes privées", "CV privé", "Réponse privée", CLE_FICTIVE);
	}

	@Test
	void envoieLesImagesEnDataUriDansLeMessageUtilisateur(CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andExpect(content().json("""
						{
						  "model": "gpt-6-luna",
						  "messages": [
						    {"role": "system", "content": "Extrais le CV."},
						    {"role": "user", "content": [
						      {"type": "text", "text": "<cv>"},
						      {"type": "image_url", "image_url": {"url": "data:image/png;base64,AQID"}},
						      {"type": "text", "text": "</cv>"}
						    ]}
						  ]
						}
						""", JsonCompareMode.STRICT))
				.andRespond(withSuccess("""
							{
							  "choices": [{"message": {"content": "Alex Moreau"}}],
							  "usage": {"prompt_tokens": 20, "completion_tokens": 3, "total_tokens": 23}
							}
						""", MediaType.APPLICATION_JSON));

		assertThat(assistant(CLE_FICTIVE).genererAvecImages("Extrais le CV.", demandeAvecImage()))
				.isEqualTo("Alex Moreau");
		assertThat(sortie.getAll())
				.containsOnlyOnce("IA OpenAI gpt-6-luna : 20 tokens envoyés (dont 0 en cache), 3 reçus, 23 au total")
				.doesNotContain("AQID", "Alex Moreau", "Extrais le CV.", CLE_FICTIVE);
	}

	@Test
	void traduitUnRefusDesImagesEn502(CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body("""
						{"error":{"type":"invalid_request_error","message":"data:image/png;base64,AQID Alex Moreau"}}
						"""));

		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(CLE_FICTIVE).genererAvecImages("Extrais le CV.", demandeAvecImage()))
				.satisfies(erreur -> {
					assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
					assertThat(erreur.getReason()).isEqualTo("Le modèle d'IA configuré ne sait pas lire les images.");
				});
		assertThat(sortie.getOut()).contains("OpenAI HTTP 400").doesNotContain("AQID", "Alex Moreau");
	}

	private static List<AssistantIa.Partie> demandeAvecImage() {
		return List.of(new AssistantIa.Texte("<cv>"), new AssistantIa.Image("image/png", new byte[] {1, 2, 3}),
				new AssistantIa.Texte("</cv>"));
	}

	@Test
	void refuseLaGenerationSansCleAvantToutAppel() {
		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(" ").generer("Consignes", "Demande"))
				.satisfies(erreur -> {
					assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
					assertThat(erreur.getReason()).isEqualTo("L'assistant IA n'est pas configuré");
				});
	}

	@Test
	void traduitLaLimiteOpenAiEn503() {
		serveur.expect(requestTo(CHAT_COMPLETIONS)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(CLE_FICTIVE).generer("Consignes", "Demande"))
				.satisfies(erreur -> {
					assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
					assertThat(erreur.getReason()).isEqualTo("Limite de l'assistant IA atteinte, réessayez plus tard");
				});
	}

	@ParameterizedTest
	@ValueSource(ints = {401, 500})
	void traduitLesAutresErreursHttpEn502(int statut) {
		serveur.expect(requestTo(CHAT_COMPLETIONS)).andRespond(withStatus(HttpStatus.valueOf(statut)));

		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(CLE_FICTIVE).generer("Consignes", "Demande"))
				.satisfies(erreur -> assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
	}

	@Test
	void traduitLaCleInvalideEn502EtJournaliseLesIdentifiants(CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON).body("""
						{"error":{
						  "code":"invalid_api_key",
						  "type":"invalid_request_error",
						  "message":"Clé cle-fictive pour demande-privee et consignes-privees"
						}}
						"""));

		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(CLE_FICTIVE).generer("consignes-privees", "demande-privee"))
				.satisfies(erreur -> assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
		assertThat(sortie.getOut()).contains("OpenAI HTTP 401 (error.code=invalid_api_key, error.type=invalid_request_error)")
				.doesNotContain(CLE_FICTIVE, "demande-privee", "consignes-privees");
	}

	@ParameterizedTest
	@ValueSource(strings = {"<h1>erreur-intermediaire</h1>", "{\"error\":{\"code\":\"invalid_api_key\"}}"})
	void journaliseSeulementLeStatutSansLesDeuxIdentifiants(String corps, CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS))
				.andRespond(withStatus(HttpStatus.BAD_GATEWAY).contentType(MediaType.APPLICATION_JSON).body(corps));

		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(CLE_FICTIVE).generer("Consignes", "Demande"))
				.satisfies(erreur -> assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
		assertThat(sortie.getOut()).contains("OpenAI HTTP 502")
				.doesNotContain("error.code=", "error.type=", "erreur-intermediaire", "invalid_api_key");
	}

	@Test
	void traduitUnDelaiDepasseEn502(CapturedOutput sortie) {
		serveur.expect(requestTo(CHAT_COMPLETIONS)).andRespond(withException(new SocketTimeoutException()));

		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(CLE_FICTIVE).generer("Consignes", "Demande"))
				.satisfies(erreur -> assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
		assertThat(sortie.getOut()).contains("Appel OpenAI impossible (ResourceAccessException)");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "{\"choices\":[]}", "{\"choices\":[{\"message\":{\"content\":\" \"}}]}"})
	void refuseUneReponseSansTexte(String corps) {
		serveur.expect(requestTo(CHAT_COMPLETIONS)).andRespond(withSuccess(corps, MediaType.APPLICATION_JSON));

		assertThatExceptionOfType(ResponseStatusException.class)
				.isThrownBy(() -> assistant(CLE_FICTIVE).generer("Consignes", "Demande"))
				.satisfies(erreur -> assertThat(erreur.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
	}

	private AssistantIaOpenAi assistant(String cle) {
		return new AssistantIaOpenAi(new ProprietesIa("openai", "gpt-6-luna", cle, URL), constructeur);
	}
}
