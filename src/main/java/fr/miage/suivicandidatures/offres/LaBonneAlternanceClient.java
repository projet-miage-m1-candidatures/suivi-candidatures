package fr.miage.suivicandidatures.offres;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Cherche des offres d'alternance avec l'API La bonne alternance.
 * <p>
 * Documentation : https://api.apprentissage.beta.gouv.fr/fr/documentation-technique (route {@code GET /job/v1/search}).
 * La clé d'API vient du fichier .env (variable LBA_API_KEY) : elle n'est jamais écrite dans le code.
 */
@Component
public class LaBonneAlternanceClient implements SourceOffres {

    private static final ZoneId FUSEAU_FRANCE = ZoneId.of("Europe/Paris");
    /** Tailles maximales des colonnes de la table offre. */
    private static final int TAILLE_TEXTE_COURT = 255;
    private static final int TAILLE_TYPE_CONTRAT = 100;
    private static final int TAILLE_URL = 2048;

    private final RestClient restClient;
    private final boolean configure;

    @Autowired
    public LaBonneAlternanceClient(@Value("${offres.lba.url}") String url,
                                   @Value("${offres.lba.cle-api:}") String cleApi) {
        this(RestClient.builder().requestFactory(avecDelais()), url, cleApi);
    }

    /** Utilisé par les tests, pour remplacer le vrai serveur par un faux. */
    LaBonneAlternanceClient(RestClient.Builder builder, String url, String cleApi) {
        this.configure = cleApi != null && !cleApi.isBlank();
        this.restClient = builder
                .baseUrl(url)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + (configure ? cleApi.strip() : ""))
                .build();
    }

    /** Sans délai maximum, une API lente bloquerait notre serveur indéfiniment. */
    private static SimpleClientHttpRequestFactory avecDelais() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        return factory;
    }

    @Override
    public List<Offre> rechercher(CriteresRecherche criteres) {
        if (!configure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "La recherche d'offres n'est pas configurée : la clé LBA_API_KEY manque dans le fichier .env");
        }
        Reponse reponse;
        try {
            reponse = restClient.get()
                    .uri(uri -> {
                        uri.path("/job/v1/search");
                        // Sans métier, l'API renvoie les offres les plus récentes, tous métiers confondus
                        if (criteres.metier() != null) {
                            uri.queryParam("romes", String.join(",", criteres.metier().getCodesRome()));
                        }
                        if (criteres.departement() != null) {
                            uri.queryParam("departements", criteres.departement());
                        }
                        return uri.build();
                    })
                    .retrieve()
                    .body(Reponse.class);
        } catch (RestClientException e) {
            // Erreur de La bonne alternance (clé refusée, panne, délai dépassé) : ce n'est pas la faute du candidat
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "La bonne alternance ne répond pas pour le moment. Réessayez plus tard.", e);
        }
        if (reponse == null || reponse.jobs() == null) {
            return List.of();
        }
        return reponse.jobs().stream()
                .filter(job -> job.identifier() != null && job.offer() != null)
                .filter(job -> texte(job.identifier().id()) != null && texte(job.offer().title()) != null)
                .map(LaBonneAlternanceClient::versOffre)
                .toList();
    }

    private static Offre versOffre(Job job) {
        Offer offer = job.offer();
        Workplace workplace = job.workplace();
        return Offre.builder(SourceOffre.LA_BONNE_ALTERNANCE, job.identifier().id(),
                        tronquer(texte(offer.title()), TAILLE_TEXTE_COURT))
                .entreprise(workplace == null ? null : tronquer(premierTexte(
                        workplace.name(), workplace.brand(), workplace.legalName()), TAILLE_TEXTE_COURT))
                .lieu(workplace == null || workplace.location() == null ? null
                        : tronquer(texte(workplace.location().address()), TAILLE_TEXTE_COURT))
                .typeContrat(tronquer(typeContrat(job.contract()), TAILLE_TYPE_CONTRAT))
                .description(texte(offer.description()))
                .url(job.apply() == null ? null : urlWeb(job.apply().url()))
                .datePublication(offer.publication() == null ? null : date(offer.publication().creation()))
                .build();
    }

    /** "Alternance", précisé par le type de contrat s'il est connu : "Alternance · Apprentissage". */
    private static String typeContrat(Contract contract) {
        if (contract == null || contract.type() == null || contract.type().isEmpty()) {
            return "Alternance";
        }
        return "Alternance · " + String.join(" / ", contract.type());
    }

    /** Certaines offres contiennent des codes HTML (par exemple "&amp;" pour "&") : on les remet en texte normal. */
    private static String texte(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        return HtmlUtils.htmlUnescape(valeur).strip();
    }

    private static String premierTexte(String... valeurs) {
        return Stream.of(valeurs).map(LaBonneAlternanceClient::texte).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static String tronquer(String valeur, int tailleMax) {
        return valeur == null || valeur.length() <= tailleMax ? valeur : valeur.substring(0, tailleMax);
    }

    /** On ne garde que les liens http(s) : un lien "javascript:" serait dangereux dans la page. */
    private static String urlWeb(String url) {
        String propre = texte(url);
        if (propre == null || propre.length() > TAILLE_URL) {
            return null;
        }
        return propre.startsWith("https://") || propre.startsWith("http://") ? propre : null;
    }

    /** "2026-11-26T13:41:17.779Z" -> le 26/11/2026, à l'heure française. */
    private static LocalDate date(String instant) {
        if (instant == null) {
            return null;
        }
        try {
            return Instant.parse(instant).atZone(FUSEAU_FRANCE).toLocalDate();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // ----- Format JSON renvoyé par La bonne alternance (seulement les champs utilisés) -----

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Reponse(List<Job> jobs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Job(Identifier identifier, Workplace workplace, Contract contract, Offer offer, Apply apply) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Identifier(String id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Workplace(String name, String brand,
                     @JsonProperty("legal_name") String legalName,
                     Location location) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Location(String address) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Contract(List<String> type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Offer(String title, String description, Publication publication) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Publication(String creation) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Apply(String url) {
    }
}
