-- Mise en forme de la lettre (mêmes choix que le CV). NULL : la lettre suit le CV dont elle est issue.
ALTER TABLE lettre_motivation
    ADD COLUMN police     VARCHAR(30),
    ADD COLUMN couleur    VARCHAR(30),
    ADD COLUMN taille     VARCHAR(30),
    ADD COLUMN interligne VARCHAR(30);
