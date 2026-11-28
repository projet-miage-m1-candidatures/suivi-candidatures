package fr.miage.suivicandidatures.offres;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Teste le client sans appeler le vrai site : un faux serveur (MockRestServiceServer) répond à sa place
 * avec une réponse copiée du format réel de La bonne alternance.
 */
class LaBonneAlternanceClientTest {

    private static final String URL = "https://lba.test/api";

    /** Deux offres au format de l'API ; la seconde n'a ni entreprise « name », ni type de contrat, ni lien. */
    private static final String REPONSE = """
            {
              "jobs": [
                {
                  "identifier": { "id": "6b08", "partner_label": "offres_emploi_lba" },
                  "workplace": {
                    "name": "Inserm", "brand": null, "legal_name": "INSTITUT NATIONAL",
                    "location": { "address": "92200 Neuilly-sur-Seine" }
                  },
                  "contract": { "type": ["Apprentissage"], "duration": 24 },
                  "offer": {
                    "title": "Technicien support &amp; automatisation",
                    "description": "Missions : développer des API.",
                    "publication": { "creation": "2026-11-25T23:30:00.000Z" }
                  },
                  "apply": { "url": "https://labonnealternance.apprentissage.beta.gouv.fr/emploi/6b08" }
                },
                {
                  "identifier": { "id": "FT-42" },
                  "workplace": { "name": null, "legal_name": "ARKEMA FRANCE", "location": null },
                  "offer": { "title": "Analyste d'étude informatique" },
                  "apply": { "url": "javascript:alert(1)" }
                },
                {
                  "identifier": { "id": "sans-titre" },
                  "offer": { "title": "  " }
                }
              ],
              "recruiters": [],
              "warnings": []
            }
            """;

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(builder).build();

    @Test
    void envoie_les_codes_rome_le_departement_et_la_cle() {
        LaBonneAlternanceClient client = new LaBonneAlternanceClient(builder, URL, "cle-de-test");
        serveur.expect(requestTo(URL + "/job/v1/search?romes=M1811,M1851&departements=92"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer cle-de-test"))
                .andRespond(withSuccess("{\"jobs\": []}", MediaType.APPLICATION_JSON));

        List<Offre> offres = client.rechercher(new CriteresRecherche(MetierRecherche.DATA, "92"));

        assertThat(offres).isEmpty();
        serveur.verify();
    }

    @Test
    void sans_departement_cherche_dans_toute_la_france() {
        LaBonneAlternanceClient client = new LaBonneAlternanceClient(builder, URL, "cle-de-test");
        serveur.expect(requestTo(URL + "/job/v1/search?romes=M1811,M1851"))
                .andRespond(withSuccess("{\"jobs\": []}", MediaType.APPLICATION_JSON));

        client.rechercher(new CriteresRecherche(MetierRecherche.DATA, null));

        serveur.verify();
    }

    @Test
    void sans_metier_n_envoie_pas_de_code_rome() {
        LaBonneAlternanceClient client = new LaBonneAlternanceClient(builder, URL, "cle-de-test");
        serveur.expect(requestTo(URL + "/job/v1/search?departements=75"))
                .andRespond(withSuccess("{\"jobs\": []}", MediaType.APPLICATION_JSON));

        client.rechercher(new CriteresRecherche("data", null, "75"));

        serveur.verify();
    }

    @Test
    void transforme_les_offres_recues_en_offres_de_l_application() {
        LaBonneAlternanceClient client = new LaBonneAlternanceClient(builder, URL, "cle-de-test");
        serveur.expect(requestTo(URL + "/job/v1/search?romes=M1811,M1851"))
                .andRespond(withSuccess(REPONSE, MediaType.APPLICATION_JSON));

        List<Offre> offres = client.rechercher(new CriteresRecherche(MetierRecherche.DATA, null));

        // L'offre sans titre est ignorée
        assertThat(offres).hasSize(2);

        Offre premiere = offres.getFirst();
        assertThat(premiere.getSource()).isEqualTo(SourceOffre.LA_BONNE_ALTERNANCE);
        assertThat(premiere.getIdExterne()).isEqualTo("6b08");
        assertThat(premiere.getTitre()).isEqualTo("Technicien support & automatisation");
        assertThat(premiere.getEntreprise()).isEqualTo("Inserm");
        assertThat(premiere.getLieu()).isEqualTo("92200 Neuilly-sur-Seine");
        assertThat(premiere.getTypeContrat()).isEqualTo("Alternance · Apprentissage");
        assertThat(premiere.getDescription()).isEqualTo("Missions : développer des API.");
        assertThat(premiere.getUrl()).isEqualTo("https://labonnealternance.apprentissage.beta.gouv.fr/emploi/6b08");
        // 23h30 en heure universelle = 0h30 le lendemain en France
        assertThat(premiere.getDatePublication()).isEqualTo(LocalDate.of(2026, 11, 26));

        Offre seconde = offres.get(1);
        assertThat(seconde.getEntreprise()).isEqualTo("ARKEMA FRANCE");
        assertThat(seconde.getLieu()).isNull();
        assertThat(seconde.getTypeContrat()).isEqualTo("Alternance");
        assertThat(seconde.getUrl()).as("un lien javascript: est refusé").isNull();
        assertThat(seconde.getDatePublication()).isNull();
    }

    @Test
    void repond_502_quand_la_bonne_alternance_est_en_erreur() {
        LaBonneAlternanceClient client = new LaBonneAlternanceClient(builder, URL, "cle-refusee");
        serveur.expect(requestTo(URL + "/job/v1/search?romes=M1811,M1851"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.rechercher(new CriteresRecherche(MetierRecherche.DATA, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_GATEWAY);
    }

    @Test
    void repond_503_sans_appeler_le_site_quand_la_cle_manque() {
        LaBonneAlternanceClient client = new LaBonneAlternanceClient(builder, URL, "  ");

        assertThatThrownBy(() -> client.rechercher(new CriteresRecherche(MetierRecherche.DATA, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        serveur.verify();
    }
}
