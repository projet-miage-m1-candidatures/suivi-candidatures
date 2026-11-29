package fr.miage.suivicandidatures.offres;

import org.springframework.web.util.HtmlUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lit les informations d'une offre dans le code HTML de sa page.
 * <p>
 * Beaucoup de sites d'offres décrivent l'offre dans un bloc {@code <script type="application/ld+json">} au format
 * schema.org « JobPosting » (pour Google). On le cherche en premier ; sinon on garde le titre de la page.
 */
public final class ExtracteurOffre {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern BLOC_JSON_LD = Pattern.compile(
            "<script[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TITRE_PAGE = Pattern.compile("<title[^>]*>(.*?)</title>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern RETOUR_LIGNE = Pattern.compile("<\\s*(br|/p|/li|/h\\d|/div)\\s*/?>",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BALISE = Pattern.compile("<[^>]+>");

    private ExtracteurOffre() {
    }

    /** Ce qu'on a pu lire sur la page. Tous les champs peuvent être vides, sauf le titre. */
    public record InfosOffre(String titre, String entreprise, String lieu, String typeContrat,
                             String description, LocalDate datePublication) {
    }

    public static InfosOffre extraire(String html, URI adresse) {
        if (html != null) {
            Optional<JsonNode> annonce = trouverJobPosting(html);
            if (annonce.isPresent() && texte(annonce.get().path("title")) != null) {
                return depuisJobPosting(annonce.get());
            }
            Matcher titre = TITRE_PAGE.matcher(html);
            if (titre.find() && enTexte(titre.group(1)) != null) {
                return new InfosOffre(enTexte(titre.group(1)), null, null, null, null, null);
            }
        }
        return lienSeul(adresse);
    }

    /** Quand la page est inaccessible ou vide : le titre est le nom du site, par exemple « Offre sur www.indeed.com ». */
    public static InfosOffre lienSeul(URI adresse) {
        return new InfosOffre("Offre sur " + adresse.getHost(), null, null, null, null, null);
    }

    private static Optional<JsonNode> trouverJobPosting(String html) {
        Matcher bloc = BLOC_JSON_LD.matcher(html);
        while (bloc.find()) {
            try {
                Optional<JsonNode> trouve = chercher(JSON.readTree(bloc.group(1).strip()));
                if (trouve.isPresent()) {
                    return trouve;
                }
            } catch (JacksonException e) {
                // Bloc mal formé : on passe au suivant
            }
        }
        return Optional.empty();
    }

    /** Le JobPosting peut être seul, dans une liste, ou dans "@graph". */
    private static Optional<JsonNode> chercher(JsonNode noeud) {
        if (noeud == null) {
            return Optional.empty();
        }
        if (noeud.isArray()) {
            for (JsonNode element : noeud.values()) {
                Optional<JsonNode> trouve = chercher(element);
                if (trouve.isPresent()) {
                    return trouve;
                }
            }
            return Optional.empty();
        }
        if (noeud.isObject()) {
            if (estJobPosting(noeud.path("@type"))) {
                return Optional.of(noeud);
            }
            return chercher(noeud.get("@graph"));
        }
        return Optional.empty();
    }

    private static boolean estJobPosting(JsonNode type) {
        if (type.isString()) {
            return type.stringValue().equalsIgnoreCase("JobPosting");
        }
        if (type.isArray()) {
            for (JsonNode t : type.values()) {
                if (t.isString() && t.stringValue().equalsIgnoreCase("JobPosting")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static InfosOffre depuisJobPosting(JsonNode annonce) {
        JsonNode entreprise = annonce.path("hiringOrganization");
        return new InfosOffre(
                texte(annonce.path("title")),
                entreprise.isObject() ? texte(entreprise.path("name")) : texte(entreprise),
                lieu(annonce.path("jobLocation")),
                listeOuTexte(annonce.path("employmentType")),
                texte(annonce.path("description")),
                date(texte(annonce.path("datePosted"))));
    }

    /** "jobLocation" : un lieu ou une liste de lieux, avec une adresse « 92000 Nanterre ». */
    private static String lieu(JsonNode jobLocation) {
        JsonNode premier = jobLocation.isArray() ? jobLocation.path(0) : jobLocation;
        JsonNode adresse = premier.path("address");
        if (adresse.isString()) {
            return texte(adresse);
        }
        List<String> morceaux = new ArrayList<>();
        for (String champ : List.of("postalCode", "addressLocality")) {
            String valeur = texte(adresse.path(champ));
            if (valeur != null) {
                morceaux.add(valeur);
            }
        }
        return morceaux.isEmpty() ? texte(adresse.path("addressRegion")) : String.join(" ", morceaux);
    }

    private static String listeOuTexte(JsonNode noeud) {
        if (noeud.isArray()) {
            List<String> valeurs = new ArrayList<>();
            for (JsonNode v : noeud.values()) {
                String t = texte(v);
                if (t != null) {
                    valeurs.add(t);
                }
            }
            return valeurs.isEmpty() ? null : String.join(" / ", valeurs);
        }
        return texte(noeud);
    }

    private static String texte(JsonNode noeud) {
        return noeud != null && noeud.isString() ? enTexte(noeud.stringValue()) : null;
    }

    /** Enlève les balises HTML (en gardant les retours à la ligne) et décode les « &amp; ». */
    static String enTexte(String html) {
        if (html == null) {
            return null;
        }
        String avecLignes = RETOUR_LIGNE.matcher(html).replaceAll("\n");
        String sansBalises = HtmlUtils.htmlUnescape(BALISE.matcher(avecLignes).replaceAll(""));
        // Si le texte était encodé deux fois (&lt;p&gt;), il reste des balises après le décodage
        sansBalises = BALISE.matcher(RETOUR_LIGNE.matcher(sansBalises).replaceAll("\n")).replaceAll("");
        String propre = sansBalises.replaceAll("[ \\t\\x0B\\f\\r]+", " ").replaceAll(" ?\\n ?", "\n")
                .replaceAll("\\n{3,}", "\n\n").strip();
        return propre.isEmpty() ? null : propre;
    }

    /** "2026-11-20" ou "2026-11-20T09:00:00+01:00". */
    private static LocalDate date(String valeur) {
        if (valeur == null) {
            return null;
        }
        try {
            return valeur.length() <= 10 ? LocalDate.parse(valeur) : OffsetDateTime.parse(valeur).toLocalDate();
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
