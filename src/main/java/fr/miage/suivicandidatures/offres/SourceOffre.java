package fr.miage.suivicandidatures.offres;

/** D'où vient une offre. */
public enum SourceOffre {
    /** Offre de l'API « Offres d'emploi v2 » de France Travail (plus proposée dans leur catalogue, gardée pour l'historique). */
    FRANCE_TRAVAIL,
    /** Offre importée depuis le lien d'un autre site. */
    LIEN,
    /** Offre d'alternance trouvée par l'API La bonne alternance (elle inclut aussi des offres France Travail). */
    LA_BONNE_ALTERNANCE,
    /** Annonce collée par un candidat, consultable uniquement par ce candidat. */
    MANUELLE
}
