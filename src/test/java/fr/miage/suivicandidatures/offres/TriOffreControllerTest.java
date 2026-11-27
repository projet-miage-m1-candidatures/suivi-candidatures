package fr.miage.suivicandidatures.offres;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste garder / passer une offre avec la vraie base et les vrais filtres de sécurité (connexion et CSRF).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TriOffreControllerTest {

    private static final long CANDIDAT = 1001L;
    private static final long AUTRE_CANDIDAT = 1002L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private TriOffreRepository triOffreRepository;

    private Offre offre;

    /** Simule un candidat connecté, comme le fait la connexion de Kyrylo (CandidatCourant lit son identifiant). */
    private static RequestPostProcessor connecte(long candidatId) {
        CandidatCourant.Identite identite = () -> candidatId;
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                identite, null, List.of(new SimpleGrantedAuthority("ROLE_CANDIDAT"))));
    }

    private static String demande(Object offreId, String choix) {
        return "{\"offreId\": " + offreId + ", \"choix\": \"" + choix + "\"}";
    }

    @BeforeEach
    void creerUneOffre() {
        offre = offreRepository.save(Offre.builder(SourceOffre.LA_BONNE_ALTERNANCE, "LBA-TRI", "Développeur Java").build());
    }

    private void trier(long candidat, String choix) throws Exception {
        mockMvc.perform(post("/api/v1/offres/tri").with(connecte(candidat)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(demande(offre.getId(), choix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offreId").value(offre.getId()))
                .andExpect(jsonPath("$.choix").value(choix));
    }

    @Test
    void une_offre_gardee_apparait_dans_mes_offres_gardees() throws Exception {
        trier(CANDIDAT, "GARDEE");

        mockMvc.perform(get("/api/v1/offres").param("choix", "GARDEE").with(connecte(CANDIDAT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(offre.getId()))
                .andExpect(jsonPath("$[0].titre").value("Développeur Java"));
    }

    @Test
    void changer_d_avis_remplace_le_choix_sans_doublon() throws Exception {
        trier(CANDIDAT, "GARDEE");
        trier(CANDIDAT, "PASSEE");

        mockMvc.perform(get("/api/v1/offres").param("choix", "GARDEE").with(connecte(CANDIDAT)))
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/v1/offres").param("choix", "PASSEE").with(connecte(CANDIDAT)))
                .andExpect(jsonPath("$", hasSize(1)));
        assertThat(triOffreRepository.findByUtilisateurIdAndOffreId(CANDIDAT, offre.getId())).isPresent();
    }

    @Test
    void un_candidat_ne_voit_pas_les_offres_gardees_d_un_autre() throws Exception {
        trier(CANDIDAT, "GARDEE");

        mockMvc.perform(get("/api/v1/offres").param("choix", "GARDEE").with(connecte(AUTRE_CANDIDAT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void annuler_retire_le_tri() throws Exception {
        trier(CANDIDAT, "GARDEE");

        mockMvc.perform(delete("/api/v1/offres/{id}/tri", offre.getId()).with(connecte(CANDIDAT)).with(csrf()))
                .andExpect(status().isNoContent());

        assertThat(triOffreRepository.findByUtilisateurIdAndOffreId(CANDIDAT, offre.getId())).isEmpty();
    }

    @Test
    void repond_404_pour_une_offre_inexistante() throws Exception {
        mockMvc.perform(post("/api/v1/offres/tri").with(connecte(CANDIDAT)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(demande(999_999, "GARDEE")))
                .andExpect(status().isNotFound());
    }

    @Test
    void repond_400_pour_un_choix_inconnu_ou_une_offre_manquante() throws Exception {
        mockMvc.perform(post("/api/v1/offres/tri").with(connecte(CANDIDAT)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(demande(offre.getId(), "ADOREE")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/offres/tri").with(connecte(CANDIDAT)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"choix\": \"GARDEE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void repond_401_sans_utilisateur_connecte() throws Exception {
        mockMvc.perform(post("/api/v1/offres/tri").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(demande(offre.getId(), "GARDEE")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/offres").param("choix", "GARDEE"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void repond_403_sans_jeton_csrf() throws Exception {
        mockMvc.perform(post("/api/v1/offres/tri").with(connecte(CANDIDAT))
                        .contentType(MediaType.APPLICATION_JSON).content(demande(offre.getId(), "GARDEE")))
                .andExpect(status().isForbidden());
        assertThat(triOffreRepository.findByUtilisateurIdAndOffreId(CANDIDAT, offre.getId())).isEmpty();
    }
}
