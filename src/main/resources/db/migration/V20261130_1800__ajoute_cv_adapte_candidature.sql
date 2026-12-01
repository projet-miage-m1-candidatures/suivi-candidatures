-- CV adapté à une offre : une copie du CV de base, liée à la candidature, que l'atelier modifie
-- sans toucher au CV de base. Supprimer la candidature (ou le CV de base) garde la copie comme un CV ordinaire.
ALTER TABLE cv
    ADD COLUMN candidature_id BIGINT REFERENCES candidature (id) ON DELETE SET NULL,
    ADD COLUMN cv_origine_id  BIGINT REFERENCES cv (id) ON DELETE SET NULL;

CREATE UNIQUE INDEX cv_une_copie_par_candidature ON cv (candidature_id) WHERE candidature_id IS NOT NULL;
