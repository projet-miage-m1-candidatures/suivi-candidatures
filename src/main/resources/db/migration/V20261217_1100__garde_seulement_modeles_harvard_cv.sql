-- Seule la famille Harvard reste : six modèles qui ne diffèrent que par leurs titres (centrés ou à gauche, filet
-- dessous, dessus ou sur la ligne). Les CV des anciens modèles passent au Classique Harvard, avec leur police et leur couleur.
ALTER TABLE cv DROP CONSTRAINT cv_modele_check;
UPDATE cv SET modele = 'SOULIGNE' WHERE modele = 'CLASSIQUE_FILETS';
UPDATE cv SET modele = 'CLASSIQUE' WHERE modele IN ('MODERNE', 'COMPACT', 'ELEGANT', 'EPURE', 'CHRONOLOGIQUE');
ALTER TABLE cv ADD CONSTRAINT cv_modele_check CHECK (modele IN (
    'CLASSIQUE', 'SOULIGNE', 'SEPARE', 'PROLONGE', 'CENTRE_SOULIGNE', 'CENTRE_SEPARE'
));
