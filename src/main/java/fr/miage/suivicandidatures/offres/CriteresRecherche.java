package fr.miage.suivicandidatures.offres;

import java.util.Objects;

/**
 * Ce que le candidat cherche.
 *
 * @param metier      le métier choisi (obligatoire)
 * @param departement numéro du département, par exemple "92" ; null pour toute la France
 */
public record CriteresRecherche(MetierRecherche metier, String departement) {

    public CriteresRecherche {
        Objects.requireNonNull(metier, "Le métier est obligatoire");
        if (departement != null && departement.isBlank()) {
            departement = null;
        }
    }
}
