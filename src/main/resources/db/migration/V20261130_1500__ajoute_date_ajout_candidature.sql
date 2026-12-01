-- Date d'ajout d'une candidature, distincte de date_candidature : « J'ai postulé » remplace celle-ci par le jour de l'envoi.
ALTER TABLE candidature ADD COLUMN date_ajout DATE;

-- Candidatures existantes : leur date d'ajout n'a pas été gardée. Pour celles déjà envoyées,
-- date_candidature est la date d'envoi : c'est la meilleure approximation disponible.
UPDATE candidature SET date_ajout = date_candidature;

ALTER TABLE candidature ALTER COLUMN date_ajout SET NOT NULL;
