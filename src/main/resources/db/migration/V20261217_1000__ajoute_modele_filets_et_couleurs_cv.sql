-- Classique Harvard 2 (titres à gauche soulignés d'un filet) et cinq couleurs de plus : bleus et gris.
ALTER TABLE cv
    DROP CONSTRAINT cv_modele_check,
    DROP CONSTRAINT cv_couleur_check,
    ADD CONSTRAINT cv_modele_check CHECK (modele IN (
        'CLASSIQUE', 'CLASSIQUE_FILETS', 'MODERNE', 'COMPACT', 'ELEGANT', 'EPURE', 'CHRONOLOGIQUE'
    )),
    ADD CONSTRAINT cv_couleur_check CHECK (couleur IN (
        'NOIR', 'MARINE', 'BLEU_FONCE', 'BLEU', 'BLEU_CLAIR', 'BORDEAUX', 'SAPIN', 'ANTHRACITE',
        'GRIS_FONCE', 'GRIS_ARDOISE', 'GRIS_MOYEN'
    ));
