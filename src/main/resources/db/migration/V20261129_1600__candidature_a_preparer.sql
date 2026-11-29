-- Parcours de candidature : une candidature naît « à préparer » à partir d'une offre qui intéresse le candidat,
-- puis passe « en attente » quand il a vraiment postulé.

-- Nouveau statut A_PREPARER (la contrainte d'origine, sans nom, s'appelle candidature_statut_check)
ALTER TABLE candidature DROP CONSTRAINT candidature_statut_check;
ALTER TABLE candidature ADD CONSTRAINT ck_candidature_statut
    CHECK (statut IN ('A_PREPARER', 'EN_ATTENTE', 'ENTRETIEN', 'REFUSEE'));

-- Offre d'origine (facultative) : si l'offre disparaît, la candidature reste
ALTER TABLE candidature ADD COLUMN offre_id BIGINT
    REFERENCES offre (id) ON DELETE SET NULL;

-- Une seule candidature par candidat et par offre
CREATE UNIQUE INDEX uk_candidature_utilisateur_offre
    ON candidature (utilisateur_id, offre_id) WHERE offre_id IS NOT NULL;
