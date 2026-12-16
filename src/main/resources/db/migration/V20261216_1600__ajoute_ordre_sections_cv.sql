-- Ordre des sections du CV (« competences,experiences,… »), un réglage comme la police ou l'interligne.
-- Vide pour les CV existants : ils gardent l'ordre par défaut (OrdreSections.DEFAUT).
ALTER TABLE cv ADD COLUMN ordre_sections VARCHAR(200);
