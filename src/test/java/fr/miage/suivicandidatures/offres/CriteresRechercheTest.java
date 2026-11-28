package fr.miage.suivicandidatures.offres;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CriteresRechercheTest {

    private static final Offre OFFRE = Offre.builder(SourceOffre.LA_BONNE_ALTERNANCE, "1", "Développeur Java / Spring (H/F)")
            .entreprise("Nordlys")
            .description("Vous rejoignez l'équipe Data pour développer des API REST.")
            .build();

    @Test
    void sans_mots_cles_toutes_les_offres_correspondent() {
        assertThat(new CriteresRecherche("   ", null, null).correspond(OFFRE)).isTrue();
        assertThat(new CriteresRecherche(null, null).correspond(OFFRE)).isTrue();
    }

    @Test
    void ignore_les_majuscules_et_les_accents() {
        assertThat(new CriteresRecherche("DEVELOPPEUR", null, null).correspond(OFFRE)).isTrue();
        assertThat(new CriteresRecherche("équipe data", null, null).correspond(OFFRE)).isTrue();
    }

    @Test
    void cherche_dans_le_titre_l_entreprise_et_la_description() {
        assertThat(new CriteresRecherche("java", null, null).correspond(OFFRE)).isTrue();
        assertThat(new CriteresRecherche("nordlys", null, null).correspond(OFFRE)).isTrue();
        assertThat(new CriteresRecherche("rest", null, null).correspond(OFFRE)).isTrue();
    }

    @Test
    void tous_les_mots_doivent_etre_presents() {
        assertThat(new CriteresRecherche("java spring", null, null).correspond(OFFRE)).isTrue();
        assertThat(new CriteresRecherche("java marketing", null, null).correspond(OFFRE)).isFalse();
    }

    @Test
    void un_departement_vide_vaut_toute_la_france() {
        assertThat(new CriteresRecherche("java", null, " ").departement()).isNull();
    }
}
