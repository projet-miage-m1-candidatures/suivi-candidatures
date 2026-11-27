package fr.miage.suivicandidatures.offres;

import java.net.URI;
import java.util.Optional;

/**
 * Télécharge la page web d'une offre. Séparé du reste pour pouvoir le remplacer par un faux dans les tests :
 * les tests n'appellent jamais de vrai site.
 */
public interface TelechargeurPage {

    /**
     * @param adresse un lien déjà vérifié par {@link VerificateurLien}
     * @return le code HTML de la page, ou vide si le site ne répond pas, refuse l'accès ou ne renvoie pas une page
     */
    Optional<String> telecharger(URI adresse);
}
