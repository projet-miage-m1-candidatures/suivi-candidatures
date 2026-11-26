package fr.miage.suivicandidatures.offres;

import java.util.List;

/**
 * Les métiers qu'un candidat peut choisir dans les filtres de recherche.
 * <p>
 * L'API La bonne alternance ne cherche pas par mots-clés libres, mais par codes ROME (le référentiel des métiers de
 * France Travail). Chaque choix regroupe donc plusieurs codes. Codes vérifiés le 2026-11-26 : ce sont ceux qui
 * renvoyaient des offres d'informatique.
 */
public enum MetierRecherche {

    DEVELOPPEMENT("Développement informatique", List.of("M1805", "M1855", "M1818", "M1813")),
    DATA("Data et intelligence artificielle", List.of("M1811", "M1851")),
    SYSTEMES_RESEAUX_SECURITE("Systèmes, réseaux et cybersécurité", List.of("M1801", "M1802", "M1810", "M1816", "M1819")),
    PROJET_CONSEIL_SI("Gestion de projet et conseil en SI", List.of("M1806", "M1852", "M1853", "M1858"));

    private final String libelle;
    private final List<String> codesRome;

    MetierRecherche(String libelle, List<String> codesRome) {
        this.libelle = libelle;
        this.codesRome = codesRome;
    }

    public String getLibelle() {
        return libelle;
    }

    public List<String> getCodesRome() {
        return codesRome;
    }
}
