-- Tinos : mêmes largeurs que Times New Roman, police par défaut du modèle Classique (Harvard).
ALTER TABLE cv
    DROP CONSTRAINT cv_police_check,
    ADD CONSTRAINT cv_police_check CHECK (police IN (
        'INTER', 'LATO', 'IBM_PLEX_SANS', 'SOURCE_SERIF_4', 'LORA', 'CARLITO', 'OPEN_SANS', 'ROBOTO', 'EB_GARAMOND', 'GELASIO',
        'TINOS'
    ));
