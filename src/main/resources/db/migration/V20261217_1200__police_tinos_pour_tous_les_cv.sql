-- Tous les modèles sont de la famille Harvard, en Tinos par défaut : les CV convertis gardaient la police de leur ancien modèle.
UPDATE cv SET police = 'TINOS' WHERE police <> 'TINOS';
