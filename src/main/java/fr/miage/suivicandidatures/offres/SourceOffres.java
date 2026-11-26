package fr.miage.suivicandidatures.offres;

import java.util.List;

/**
 * Un site d'offres que l'on sait interroger (patron Stratégie).
 * <p>
 * Pour ajouter un autre site plus tard, il suffit d'écrire une nouvelle classe qui implémente cette interface :
 * le service de recherche n'a pas à changer.
 */
public interface SourceOffres {

    /**
     * Cherche des offres correspondant aux critères.
     *
     * @return des offres pas encore enregistrées en base (sans identifiant)
     */
    List<Offre> rechercher(CriteresRecherche criteres);
}
