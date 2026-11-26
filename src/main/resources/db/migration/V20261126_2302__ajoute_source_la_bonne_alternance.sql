-- Nouvelle source d'offres : l'API La bonne alternance (offres d'alternance, dont celles de France Travail).
-- On remplace la contrainte qui liste les sources autorisées.
ALTER TABLE offre DROP CONSTRAINT ck_offre_source;
ALTER TABLE offre ADD CONSTRAINT ck_offre_source
    CHECK (source IN ('FRANCE_TRAVAIL', 'LIEN', 'LA_BONNE_ALTERNANCE'));
