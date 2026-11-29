package fr.miage.suivicandidatures.offres;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ExtracteurOffreTest {

    private static final URI ADRESSE = URI.create("https://www.exemple-emploi.fr/offres/42");

    @Test
    void lit_une_offre_au_format_schema_org_job_posting() {
        String html = """
                <html><head><title>Titre de la page</title>
                <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "JobPosting",
                  "title": "Développeur Java &amp; Spring (H/F)",
                  "hiringOrganization": { "@type": "Organization", "name": "ACME" },
                  "jobLocation": [{ "@type": "Place",
                    "address": { "postalCode": "92000", "addressLocality": "Nanterre" } }],
                  "employmentType": ["INTERN", "FULL_TIME"],
                  "datePosted": "2026-11-20T09:00:00+01:00",
                  "description": "<p>Missions :</p><ul><li>API REST</li><li>Tests</li></ul>"
                }
                </script></head><body></body></html>
                """;

        ExtracteurOffre.InfosOffre infos = ExtracteurOffre.extraire(html, ADRESSE);

        assertThat(infos.titre()).isEqualTo("Développeur Java & Spring (H/F)");
        assertThat(infos.entreprise()).isEqualTo("ACME");
        assertThat(infos.lieu()).isEqualTo("92000 Nanterre");
        assertThat(infos.typeContrat()).isEqualTo("INTERN / FULL_TIME");
        assertThat(infos.datePublication()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(infos.description()).isEqualTo("Missions :\nAPI REST\nTests");
    }

    @Test
    void trouve_le_job_posting_dans_un_graph_apres_un_bloc_mal_forme() {
        String html = """
                <script type="application/ld+json">{ pas du json </script>
                <script type='application/ld+json'>
                { "@graph": [ { "@type": "WebPage" },
                              { "@type": ["JobPosting"], "title": "Stage data", "hiringOrganization": "Kobalt" } ] }
                </script>
                """;

        ExtracteurOffre.InfosOffre infos = ExtracteurOffre.extraire(html, ADRESSE);

        assertThat(infos.titre()).isEqualTo("Stage data");
        assertThat(infos.entreprise()).isEqualTo("Kobalt");
    }

    @Test
    void garde_le_titre_de_la_page_sans_donnees_structurees() {
        ExtracteurOffre.InfosOffre infos = ExtracteurOffre.extraire(
                "<html><head><title> Alternance développeur | Site </title></head></html>", ADRESSE);

        assertThat(infos.titre()).isEqualTo("Alternance développeur | Site");
        assertThat(infos.entreprise()).isNull();
    }

    @Test
    void utilise_le_nom_du_site_quand_la_page_est_vide() {
        assertThat(ExtracteurOffre.extraire("<html></html>", ADRESSE).titre())
                .isEqualTo("Offre sur www.exemple-emploi.fr");
    }

    @Test
    void enleve_le_html_meme_encode_deux_fois() {
        assertThat(ExtracteurOffre.enTexte("&lt;b&gt;Profil&lt;/b&gt; :<br>Bac+3 <script>x</script>"))
                .isEqualTo("Profil :\nBac+3 x");
    }
}
