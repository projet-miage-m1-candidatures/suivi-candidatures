package fr.miage.suivicandidatures.offres;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Télécharge une page d'offre avec des limites de sécurité (OWASP, SSRF) :
 * délais maximum, taille maximum, et redirections suivies à la main (3 au plus), chacune revérifiée.
 */
@Component
public class TelechargeurPageHttp implements TelechargeurPage {

    static final int REDIRECTIONS_MAX = 3;
    static final int TAILLE_MAX_OCTETS = 2 * 1024 * 1024;
    private static final Duration DELAI = Duration.ofSeconds(10);
    private static final Pattern CHARSET = Pattern.compile("charset=\"?([\\w.:-]+)", Pattern.CASE_INSENSITIVE);

    private final VerificateurLien verificateurLien;
    private final HttpClient client;

    public TelechargeurPageHttp(VerificateurLien verificateurLien) {
        this.verificateurLien = verificateurLien;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                // On ne laisse pas Java suivre les redirections tout seul : chacune doit être revérifiée
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public Optional<String> telecharger(URI adresse) {
        URI courante = adresse;
        try {
            for (int i = 0; i <= REDIRECTIONS_MAX; i++) {
                HttpRequest requete = HttpRequest.newBuilder(courante)
                        .timeout(DELAI)
                        .header("Accept", "text/html,application/xhtml+xml")
                        .header("User-Agent", "SuiviCandidatures/1.0 (projet etudiant)")
                        .GET()
                        .build();
                HttpResponse<InputStream> reponse = client.send(requete, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream corps = reponse.body()) {
                    int statut = reponse.statusCode();
                    if (statut >= 300 && statut < 400) {
                        Optional<String> location = reponse.headers().firstValue("Location");
                        if (location.isEmpty()) {
                            return Optional.empty();
                        }
                        courante = courante.resolve(location.get().strip());
                        verificateurLien.verifierAdresse(courante); // une redirection vers une adresse interne est refusée
                        continue;
                    }
                    String type = reponse.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
                    if (statut != 200 || !type.contains("html")) {
                        return Optional.empty(); // site qui bloque (403…), page absente, ou fichier qui n'est pas une page
                    }
                    return Optional.of(lireAvecLimite(corps, encodage(type)));
                }
            }
            return Optional.empty(); // trop de redirections
        } catch (IOException | IllegalArgumentException e) {
            return Optional.empty(); // site injoignable ou délai dépassé : l'offre sera créée avec le lien seul
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    /** Lit au plus TAILLE_MAX_OCTETS : une page énorme ne doit pas remplir la mémoire du serveur. */
    private static String lireAvecLimite(InputStream corps, Charset encodage) throws IOException {
        byte[] octets = corps.readNBytes(TAILLE_MAX_OCTETS);
        return new String(octets, encodage);
    }

    private static Charset encodage(String contentType) {
        Matcher m = CHARSET.matcher(contentType);
        if (m.find()) {
            try {
                return Charset.forName(m.group(1));
            } catch (IllegalArgumentException e) {
                return StandardCharsets.UTF_8;
            }
        }
        return StandardCharsets.UTF_8;
    }
}
