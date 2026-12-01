package fr.miage.suivicandidatures.offres;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Vérifie qu'un lien d'offre peut être téléchargé par le serveur sans danger.
 * <p>
 * Risque : le serveur télécharge une adresse choisie par l'utilisateur. Sans contrôle, quelqu'un pourrait lui faire
 * lire des machines internes (base de données, services du réseau, adresse 169.254.169.254 des hébergeurs…).
 * C'est la faille SSRF de l'OWASP. On n'accepte donc que http(s), sur les ports web, vers des adresses publiques.
 * Chaque redirection est revérifiée avec cette même classe.
 */
@Component
public class VerificateurLien {

    static final int TAILLE_MAX_LIEN = 2048;

    /** Vérifie le texte saisi par le candidat et le transforme en adresse propre (sans la partie après #). */
    public URI verifier(String lien) {
        URI uri = verifierPourAffichage(lien);
        verifierDestinationPublique(uri);
        try {
            // La partie après # ne change pas la page : on l'enlève pour reconnaître les doublons
            return new URI(uri.getScheme().toLowerCase(Locale.ROOT), uri.getRawAuthority(), uri.getRawPath(),
                    uri.getRawQuery(), null);
        } catch (URISyntaxException e) {
            throw refus("Ce lien n'est pas une adresse web valide.");
        }
    }

    /** Valide un lien destiné à être affiché, sans connexion au site. */
    URI verifierPourAffichage(String lien) {
        if (lien == null || lien.isBlank()) {
            throw refus("Le lien de l'offre est obligatoire.");
        }
        String propre = lien.strip();
        if (propre.length() > TAILLE_MAX_LIEN) {
            throw refus("Le lien est trop long.");
        }
        URI uri;
        try {
            uri = new URI(propre);
        } catch (URISyntaxException e) {
            throw refus("Ce lien n'est pas une adresse web valide.");
        }
        verifierFormatAdresse(uri);
        return uri;
    }

    /** Vérifie une adresse : protocole, absence d'identifiants, port, et machine publique. */
    public void verifierAdresse(URI uri) {
        verifierFormatAdresse(uri);
        verifierDestinationPublique(uri);
    }

    private static void verifierFormatAdresse(URI uri) {
        String protocole = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!protocole.equals("http") && !protocole.equals("https")) {
            throw refus("Seuls les liens http:// et https:// sont acceptés.");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw refus("Ce lien n'est pas une adresse web valide.");
        }
        if (uri.getRawUserInfo() != null) {
            throw refus("Les liens contenant un identifiant ou un mot de passe sont refusés.");
        }
        if (uri.getPort() != -1 && uri.getPort() != 80 && uri.getPort() != 443) {
            throw refus("Seuls les ports web habituels (80 et 443) sont acceptés.");
        }
    }

    private static void verifierDestinationPublique(URI uri) {
        InetAddress[] adresses;
        try {
            adresses = InetAddress.getAllByName(uri.getHost());
        } catch (UnknownHostException e) {
            throw refus("Ce site est introuvable. Vérifiez le lien.");
        }
        for (InetAddress adresse : adresses) {
            if (!estPublique(adresse)) {
                throw refus("Ce lien vise une adresse interne : il est refusé.");
            }
        }
    }

    /** Une adresse publique d'Internet, et non une adresse locale, privée ou réservée. */
    static boolean estPublique(InetAddress adresse) {
        if (adresse.isAnyLocalAddress() || adresse.isLoopbackAddress() || adresse.isLinkLocalAddress()
                || adresse.isSiteLocalAddress() || adresse.isMulticastAddress()) {
            return false;
        }
        byte[] octets = adresse.getAddress();
        if (adresse instanceof Inet4Address) {
            int premier = octets[0] & 0xFF;
            int second = octets[1] & 0xFF;
            return premier != 0                                   // 0.0.0.0/8
                    && !(premier == 100 && second >= 64 && second <= 127) // 100.64.0.0/10 (réseau des opérateurs)
                    && !(premier == 192 && second == 0 && (octets[2] & 0xFF) == 0) // 192.0.0.0/24
                    && !(premier == 198 && (second == 18 || second == 19))  // 198.18.0.0/15 (tests)
                    && premier < 240;                             // 240.0.0.0/4 (réservé) et 255.255.255.255
        }
        if (adresse instanceof Inet6Address) {
            int premier = octets[0] & 0xFF;
            boolean uniqueLocale = (premier & 0xFE) == 0xFC;      // fc00::/7
            boolean ipv4Integree = estIpv4Integree(octets);       // ::ffff:10.0.0.1 par exemple
            return !uniqueLocale && !ipv4Integree;
        }
        return false;
    }

    /** Adresses IPv6 qui cachent une adresse IPv4 (::ffff:a.b.c.d ou ::a.b.c.d) : on les refuse par prudence. */
    private static boolean estIpv4Integree(byte[] octets) {
        for (int i = 0; i < 10; i++) {
            if (octets[i] != 0) {
                return false;
            }
        }
        return (octets[10] == 0 && octets[11] == 0) || (octets[10] == (byte) 0xFF && octets[11] == (byte) 0xFF);
    }

    private static ResponseStatusException refus(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
