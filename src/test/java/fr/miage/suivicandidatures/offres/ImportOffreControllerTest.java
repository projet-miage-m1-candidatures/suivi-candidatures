package fr.miage.suivicandidatures.offres;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste l'import par lien avec la vraie base et la vraie sécurité, mais sans Internet :
 * le téléchargement de la page est remplacé par un faux qui renvoie un HTML choisi par le test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ImportOffreControllerTest {

    private static final long CANDIDAT = 2001L;
    /** Adresse IP publique écrite en chiffres : la vérification du lien n'a pas besoin d'Internet. */
    private static final String LIEN = "https://93.184.215.14/offres/42";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private TriOffreRepository triOffreRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    @MockitoBean
    private TelechargeurPage telechargeurPage;

    private static RequestPostProcessor connecte(long candidatId) {
        CandidatCourant.Identite identite = () -> candidatId;
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                identite, null, List.of(new SimpleGrantedAuthority("ROLE_CANDIDAT"))));
    }

    private ResultActions importer(String lien) throws Exception {
        return mockMvc.perform(post("/api/v1/offres/import").with(connecte(CANDIDAT)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"url\": \"" + lien + "\"}"));
    }

    @Test
    void importe_l_offre_lue_sur_la_page_et_la_garde_pour_le_candidat() throws Exception {
        when(telechargeurPage.telecharger(URI.create(LIEN))).thenReturn(Optional.of("""
                <script type="application/ld+json">
                {"@type": "JobPosting", "title": "Développeur web", "hiringOrganization": {"name": "Corail"}}
                </script>"""));

        importer(LIEN + "#postuler")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.source").value("LIEN"))
                .andExpect(jsonPath("$.titre").value("Développeur web"))
                .andExpect(jsonPath("$.entreprise").value("Corail"))
                .andExpect(jsonPath("$.url").value(LIEN));

        Offre offre = offreRepository.findBySourceAndIdExterne(SourceOffre.LIEN, LIEN).orElseThrow();
        assertThat(triOffreRepository.findByUtilisateurIdAndOffreId(CANDIDAT, offre.getId()))
                .get().extracting(TriOffre::getChoix).isEqualTo(ChoixTri.GARDEE);
    }

    @Test
    void cree_l_offre_avec_le_lien_seul_quand_le_site_bloque() throws Exception {
        when(telechargeurPage.telecharger(any())).thenReturn(Optional.empty());

        importer(LIEN)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value("Offre sur 93.184.215.14"))
                .andExpect(jsonPath("$.url").value(LIEN));
    }

    @Test
    void demande_la_saisie_manuelle_quand_le_texte_est_requis_et_inaccessible() throws Exception {
        when(telechargeurPage.telecharger(any())).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/v1/offres/import").with(connecte(CANDIDAT)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\": \"" + LIEN + "\", \"descriptionRequise\": true}"))
                .andExpect(status().isUnprocessableContent());
        assertThat(offreRepository.findBySourceAndIdExterne(SourceOffre.LIEN, LIEN)).isEmpty();
    }

    @Test
    void garde_une_offre_saisie_et_la_reserve_a_son_proprietaire() throws Exception {
        Long candidat = jdbc.queryForObject("""
                INSERT INTO utilisateur (email, mot_de_passe_hache, prenom, nom)
                VALUES ('saisie-offre@example.test', 'fictif', 'Alex', 'Exemple')
                RETURNING id
                """, Long.class);
        var creee = mockMvc.perform(post("/api/v1/offres/saisie").with(connecte(candidat)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                            {"titre":"Alternance data","entreprise":"Corail","lieu":"Paris",
                             "url":"https://example.test/annonce", "description":"Construire des pipelines."}
                            """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("MANUELLE"))
                .andExpect(jsonPath("$.description").value("Construire des pipelines."))
                .andReturn();
        long id = json.readTree(creee.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/v1/offres").param("choix", "GARDEE").with(connecte(candidat)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(get("/api/v1/offres/{id}", id).with(connecte(candidat)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://example.test/annonce"));
        mockMvc.perform(get("/api/v1/offres/{id}", id).with(connecte(CANDIDAT)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/offres/tri").with(connecte(CANDIDAT)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"offreId\":" + id + ",\"choix\":\"GARDEE\"}"))
                .andExpect(status().isNotFound());
        verify(telechargeurPage, never()).telecharger(any());
    }

    @Test
    void refuse_une_saisie_sans_texte() throws Exception {
        mockMvc.perform(post("/api/v1/offres/saisie").with(connecte(CANDIDAT)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titre\":\"Alternance data\",\"entreprise\":\"Corail\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void importer_deux_fois_le_meme_lien_ne_cree_pas_de_doublon() throws Exception {
        when(telechargeurPage.telecharger(any())).thenReturn(Optional.empty());
        long avant = offreRepository.count();

        importer(LIEN).andExpect(status().isOk());
        importer(LIEN).andExpect(status().isOk());

        assertThat(offreRepository.count()).isEqualTo(avant + 1);
        verify(telechargeurPage, times(1)).telecharger(any()); // la seconde fois, la page n'est même pas retéléchargée
    }

    @Test
    void refuse_un_lien_vers_une_adresse_interne_sans_rien_telecharger() throws Exception {
        importer("http://169.254.169.254/latest/meta-data/").andExpect(status().isBadRequest());
        importer("http://localhost:8080/actuator").andExpect(status().isBadRequest());
        importer("javascript:alert(1)").andExpect(status().isBadRequest());

        verify(telechargeurPage, never()).telecharger(any());
    }

    @Test
    void repond_400_sans_lien() throws Exception {
        mockMvc.perform(post("/api/v1/offres/import").with(connecte(CANDIDAT)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void repond_401_sans_utilisateur_connecte() throws Exception {
        mockMvc.perform(post("/api/v1/offres/import").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\": \"" + LIEN + "\"}"))
                .andExpect(status().isUnauthorized());
        verify(telechargeurPage, never()).telecharger(any());
    }

    @Test
    void repond_403_sans_jeton_csrf() throws Exception {
        mockMvc.perform(post("/api/v1/offres/import").with(connecte(CANDIDAT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"url\": \"" + LIEN + "\"}"))
                .andExpect(status().isForbidden());
    }
}
