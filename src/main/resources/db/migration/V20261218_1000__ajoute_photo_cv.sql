-- En-tête avec photo : l'en-tête complet, aligné à gauche, avec la photo du CV à sa gauche ou à sa droite.
ALTER TABLE cv DROP CONSTRAINT cv_entete_check;
ALTER TABLE cv ADD CONSTRAINT cv_entete_check
    CHECK (entete IN ('CENTRE', 'DEUX_PARTIES', 'PHOTO_GAUCHE', 'PHOTO_DROITE'));

-- Date de la photo du CV, null sans photo ; elle sert aussi de version à l'adresse de la photo (cache du navigateur).
ALTER TABLE cv ADD COLUMN date_photo TIMESTAMP WITH TIME ZONE;

-- La photo elle-même, à part : lire ou lister les CV ne la charge pas. Supprimée avec son CV.
CREATE TABLE cv_photo (
    cv_id BIGINT PRIMARY KEY REFERENCES cv (id) ON DELETE CASCADE,
    image BYTEA NOT NULL
);
