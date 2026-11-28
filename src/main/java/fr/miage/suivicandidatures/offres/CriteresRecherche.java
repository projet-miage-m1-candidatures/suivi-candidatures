package fr.miage.suivicandidatures.offres;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Ce que le candidat cherche. Tous les critères sont facultatifs.
 *
 * @param motsCles    mots tapés par le candidat, par exemple "data analyst" ; null pour ne pas filtrer
 * @param metier      le métier choisi dans la liste ; null pour tous les métiers
 * @param departement numéro du département, par exemple "92" ; null pour toute la France
 */
public record CriteresRecherche(String motsCles, MetierRecherche metier, String departement) {

    public CriteresRecherche {
        motsCles = motsCles == null || motsCles.isBlank() ? null : motsCles.strip();
        departement = departement == null || departement.isBlank() ? null : departement.strip();
    }

    /** Recherche sans mots-clés. */
    public CriteresRecherche(MetierRecherche metier, String departement) {
        this(null, metier, departement);
    }

    /**
     * Vrai si l'offre contient tous les mots-clés (dans son titre, son entreprise ou sa description),
     * sans tenir compte des majuscules ni des accents : « developpeur » trouve « Développeur ».
     */
    public boolean correspond(Offre offre) {
        if (motsCles == null) {
            return true;
        }
        String texte = normaliser(String.join(" ",
                valeur(offre.getTitre()), valeur(offre.getEntreprise()), valeur(offre.getDescription())));
        return mots().stream().allMatch(texte::contains);
    }

    private List<String> mots() {
        return Arrays.stream(normaliser(motsCles).split("[^\\p{L}\\p{N}+#.]+"))
                .filter(mot -> !mot.isBlank())
                .toList();
    }

    private static String valeur(String texte) {
        return texte == null ? "" : texte;
    }

    /** Minuscules et sans accents. */
    static String normaliser(String texte) {
        return Normalizer.normalize(texte, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
