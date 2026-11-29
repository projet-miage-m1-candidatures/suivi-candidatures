package fr.miage.suivicandidatures.offres;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Protection SSRF : on vérifie les liens refusés et acceptés.
 * Les adresses sont des adresses IP écrites en chiffres : le test ne dépend pas d'Internet.
 */
class VerificateurLienTest {

    private final VerificateurLien verificateur = new VerificateurLien();

    @Test
    void accepte_un_lien_https_vers_une_adresse_publique_et_enleve_le_fragment() {
        URI uri = verificateur.verifier("  HTTPS://93.184.215.14/offres/42?ref=mail#postuler  ");

        assertThat(uri).hasToString("https://93.184.215.14/offres/42?ref=mail");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ftp://93.184.215.14/offre",            // autre protocole
            "javascript:alert(1)",
            "file:///etc/passwd",
            "http://localhost/actuator",            // la machine elle-même
            "http://127.0.0.1/",
            "http://0.0.0.0/",
            "http://10.0.0.5/",                     // réseaux privés
            "http://172.16.3.4/",
            "http://192.168.1.10/",
            "http://169.254.169.254/latest/meta-data/", // adresse des hébergeurs (identifiants du serveur)
            "http://100.64.0.1/",
            "http://[::1]/",
            "http://[fd00::1]/",
            "http://[::ffff:10.0.0.1]/",            // IPv4 privée cachée dans une IPv6
            "http://93.184.215.14:5432/",           // port de la base de données
            "http://utilisateur:secret@93.184.215.14/",
            "pas un lien",
            "   "
    })
    void refuse_les_liens_dangereux_ou_invalides(String lien) {
        assertThatThrownBy(() -> verificateur.verifier(lien))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void refuse_un_lien_trop_long() {
        String lien = "https://93.184.215.14/" + "a".repeat(VerificateurLien.TAILLE_MAX_LIEN);

        assertThatThrownBy(() -> verificateur.verifier(lien)).isInstanceOf(ResponseStatusException.class);
    }
}
