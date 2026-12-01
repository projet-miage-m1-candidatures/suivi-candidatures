package fr.miage.suivicandidatures.lettres;

import fr.miage.suivicandidatures.cv.CouleurCv;
import fr.miage.suivicandidatures.cv.InterligneCv;
import fr.miage.suivicandidatures.cv.PoliceCv;
import fr.miage.suivicandidatures.cv.TailleCv;

/**
 * Police, couleur, taille et interligne de la lettre, avec les mêmes choix que le CV.
 * Une valeur null suit le CV dont la lettre est issue : lettre et CV restent assortis.
 */
public record MiseEnForme(PoliceCv police, CouleurCv couleur, TailleCv taille, InterligneCv interligne) {
}
