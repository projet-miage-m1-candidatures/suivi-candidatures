package fr.miage.suivicandidatures.lettres;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Les cinq parties d'une lettre : rédigées par l'IA ou modifiées par le candidat.
 * Le corps tient en deux ou trois paragraphes séparés par une ligne vide.
 * Nom, coordonnées, date et signature ne sont pas stockés : ils viennent du profil au moment du PDF.
 */
public record ContenuLettre(
		@NotNull @Size(max = 300) String objet,
		@NotNull @Size(max = 2000) String accroche,
		@NotNull @Size(max = 6000) String corps,
		@NotNull @Size(max = 2000) String conclusion,
		@NotNull @Size(max = 500) String politesse) {

	String partie(Partie partie) {
		return switch (partie) {
			case OBJET -> objet;
			case ACCROCHE -> accroche;
			case CORPS -> corps;
			case CONCLUSION -> conclusion;
			case POLITESSE -> politesse;
		};
	}

	ContenuLettre avec(Partie partie, String texte) {
		return new ContenuLettre(
				partie == Partie.OBJET ? texte : objet,
				partie == Partie.ACCROCHE ? texte : accroche,
				partie == Partie.CORPS ? texte : corps,
				partie == Partie.CONCLUSION ? texte : conclusion,
				partie == Partie.POLITESSE ? texte : politesse);
	}

	ContenuLettre nettoyer() {
		return new ContenuLettre(objet.strip(), accroche.strip(), corps.strip(), conclusion.strip(), politesse.strip());
	}

	/** Nombre de mots de la lettre, objet compris. */
	int mots() {
		String texte = String.join(" ", objet, accroche, corps, conclusion, politesse).strip();
		return texte.isEmpty() ? 0 : texte.split("\\s+").length;
	}
}
