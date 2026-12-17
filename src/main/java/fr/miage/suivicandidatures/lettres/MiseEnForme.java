package fr.miage.suivicandidatures.lettres;

import fr.miage.suivicandidatures.cv.CouleurCv;
import fr.miage.suivicandidatures.cv.InterligneCv;
import fr.miage.suivicandidatures.cv.PoliceCv;
import fr.miage.suivicandidatures.cv.TailleCv;

/**
 * Police, couleur, taille et interligne de la lettre, avec les mêmes choix que le CV.
 * Une police, une couleur ou un interligne null suit le CV dont la lettre est issue : lettre et CV restent assortis.
 * Une taille null vaut 11 points (TailleCv.DEFAUT_LETTRE) : une lettre se lit plus grand qu'un CV.
 */
public record MiseEnForme(PoliceCv police, CouleurCv couleur, TailleCv taille, InterligneCv interligne) {
}
