-- Les annonces saisies manuellement sont privées. Les offres des autres sources restent partagées.
ALTER TABLE offre
    ADD COLUMN proprietaire_id BIGINT REFERENCES utilisateur (id) ON DELETE CASCADE,
    DROP CONSTRAINT ck_offre_source,
    ADD CONSTRAINT ck_offre_source CHECK (source IN ('FRANCE_TRAVAIL', 'LIEN', 'LA_BONNE_ALTERNANCE', 'MANUELLE')),
    ADD CONSTRAINT ck_offre_proprietaire CHECK ((source = 'MANUELLE') = (proprietaire_id IS NOT NULL));
