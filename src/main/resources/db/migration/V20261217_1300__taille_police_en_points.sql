-- La taille de police devient un nombre de points (9 à 12, par demi-point), comme dans un traitement de texte.
-- CV : Petite (12,5 px = 9,4 pt) → 9,5 ; Normale (13,5 px) → 10 ; Grande (14,5 px = 10,9 pt) → 11.
ALTER TABLE cv DROP CONSTRAINT cv_taille_check;
ALTER TABLE cv ALTER COLUMN taille DROP DEFAULT;
ALTER TABLE cv ALTER COLUMN taille TYPE NUMERIC(3, 1) USING CASE taille
    WHEN 'PETITE' THEN 9.5
    WHEN 'GRANDE' THEN 11
    ELSE 10
END;
ALTER TABLE cv ALTER COLUMN taille SET DEFAULT 10;
ALTER TABLE cv ADD CONSTRAINT cv_taille_check CHECK (taille BETWEEN 9 AND 12 AND taille * 2 = FLOOR(taille * 2));

-- Lettre : sa propre échelle (Petite 10 pt, Normale 11 pt, Grande 12 pt) ; null garde 11 pt, sans suivre le CV.
ALTER TABLE lettre_motivation ALTER COLUMN taille TYPE NUMERIC(3, 1) USING CASE taille
    WHEN 'PETITE' THEN 10
    WHEN 'NORMALE' THEN 11
    WHEN 'GRANDE' THEN 12
END;
ALTER TABLE lettre_motivation ADD CONSTRAINT lettre_motivation_taille_check
    CHECK (taille BETWEEN 9 AND 12 AND taille * 2 = FLOOR(taille * 2));
