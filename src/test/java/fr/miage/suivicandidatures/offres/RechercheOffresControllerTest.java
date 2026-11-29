package fr.miage.suivicandidatures.offres;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste la route de recherche avec la vraie base, mais sans appeler La bonne alternance :
 * le client est remplacé par un faux (MockitoBean) qui renvoie des offres choisies par le test.
 * Les tests sont faits avec un candidat connecté (@CandidatConnecte), sauf celui qui vérifie le 401.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@CandidatConnecte(RechercheOffresControllerTest.CANDIDAT)
class RechercheOffresControllerTest {

    static final long CANDIDAT = 3001L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OffreRepository offreRepository;

    @Autowired
    private TriOffreRepository triOffreRepository;

    @MockitoBean
    private LaBonneAlternanceClient laBonneAlternance;

    private static Offre offreTrouvee(String idExterne, String titre) {
        return Offre.builder(SourceOffre.LA_BONNE_ALTERNANCE, idExterne, titre)
                .entreprise("ACME")
                .typeContrat("Alternance · Apprentissage")
                .build();
    }

    @Test
    void renvoie_les_offres_trouvees_avec_leur_identifiant_dans_notre_base() throws Exception {
        when(laBonneAlternance.rechercher(new CriteresRecherche(MetierRecherche.DEVELOPPEMENT, "92")))
                .thenReturn(List.of(offreTrouvee("LBA-1", "Développeur Java"), offreTrouvee("LBA-2", "Développeur web")));

        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "DEVELOPPEMENT").param("departement", "92"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].source").value("LA_BONNE_ALTERNANCE"))
                .andExpect(jsonPath("$[0].titre").value("Développeur Java"))
                .andExpect(jsonPath("$[1].titre").value("Développeur web"));

        assertThat(offreRepository.findBySourceAndIdExterne(SourceOffre.LA_BONNE_ALTERNANCE, "LBA-1")).isPresent();
    }

    @Test
    void n_enregistre_pas_deux_fois_une_offre_deja_connue() throws Exception {
        when(laBonneAlternance.rechercher(any()))
                .thenReturn(List.of(offreTrouvee("LBA-1", "Développeur Java")))
                .thenReturn(List.of(offreTrouvee("LBA-1", "Développeur Java"), offreTrouvee("LBA-1", "Doublon")));
        long avant = offreRepository.count();

        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "DATA")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "DATA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        assertThat(offreRepository.count()).isEqualTo(avant + 1);
    }

    @Test
    void repond_400_pour_un_metier_inconnu() throws Exception {
        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "BOULANGER"))
                .andExpect(status().isBadRequest());
        verify(laBonneAlternance, never()).rechercher(any());
    }

    @Test
    void filtre_par_mots_cles_et_n_enregistre_que_les_offres_montrees() throws Exception {
        when(laBonneAlternance.rechercher(new CriteresRecherche("java", null, "75")))
                .thenReturn(List.of(offreTrouvee("LBA-J", "Développeur Java"), offreTrouvee("LBA-M", "Chargé de marketing")));

        mockMvc.perform(get("/api/v1/offres/recherche").param("motsCles", "java").param("departement", "75"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].titre").value("Développeur Java"));

        assertThat(offreRepository.findBySourceAndIdExterne(SourceOffre.LA_BONNE_ALTERNANCE, "LBA-M")).isEmpty();
    }

    @Test
    void accepte_une_recherche_sans_aucun_critere() throws Exception {
        when(laBonneAlternance.rechercher(new CriteresRecherche(null, null, null))).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/offres/recherche"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void repond_400_pour_des_mots_cles_trop_longs() throws Exception {
        mockMvc.perform(get("/api/v1/offres/recherche").param("motsCles", "a".repeat(101)))
                .andExpect(status().isBadRequest());
        verify(laBonneAlternance, never()).rechercher(any());
    }

    @Test
    void repond_400_pour_un_departement_invalide() throws Exception {
        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "DATA").param("departement", "92&x=1"))
                .andExpect(status().isBadRequest());
        verify(laBonneAlternance, never()).rechercher(any());
    }

    @Test
    void liste_les_metiers_proposes() throws Exception {
        mockMvc.perform(get("/api/v1/offres/metiers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(MetierRecherche.values().length)))
                .andExpect(jsonPath("$[0].code").value("DEVELOPPEMENT"))
                .andExpect(jsonPath("$[0].libelle").value("Développement informatique"));
    }

    @Test
    @WithAnonymousUser
    void repond_401_sans_utilisateur_connecte() throws Exception {
        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "DATA"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/offres/metiers"))
                .andExpect(status().isUnauthorized());
        verify(laBonneAlternance, never()).rechercher(any());
    }

    @Test
    void ne_propose_plus_les_offres_deja_triees_par_le_candidat() throws Exception {
        Offre gardee = offreRepository.save(offreTrouvee("LBA-G", "Déjà gardée"));
        triOffreRepository.save(new TriOffre(CANDIDAT, gardee, ChoixTri.GARDEE));
        when(laBonneAlternance.rechercher(any()))
                .thenReturn(List.of(offreTrouvee("LBA-G", "Déjà gardée"), offreTrouvee("LBA-N", "Nouvelle")));

        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "DATA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].titre").value("Nouvelle"));
    }

    @Test
    @CandidatConnecte(3002L)
    void un_autre_candidat_voit_toujours_l_offre() throws Exception {
        Offre gardee = offreRepository.save(offreTrouvee("LBA-G", "Déjà gardée"));
        triOffreRepository.save(new TriOffre(CANDIDAT, gardee, ChoixTri.GARDEE));
        when(laBonneAlternance.rechercher(any())).thenReturn(List.of(offreTrouvee("LBA-G", "Déjà gardée")));

        mockMvc.perform(get("/api/v1/offres/recherche").param("metier", "DATA"))
                .andExpect(jsonPath("$", hasSize(1)));
    }
}
