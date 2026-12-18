-- En-tête du CV : centré (comme jusqu'ici) ou en deux parties (le nom et le poste à gauche, les coordonnées à droite).
ALTER TABLE cv
    ADD COLUMN entete VARCHAR(20) NOT NULL DEFAULT 'CENTRE'
        CHECK (entete IN ('CENTRE', 'DEUX_PARTIES'));
