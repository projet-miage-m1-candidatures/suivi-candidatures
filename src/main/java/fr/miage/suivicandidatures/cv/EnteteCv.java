package fr.miage.suivicandidatures.cv;

import com.fasterxml.jackson.annotation.JsonCreator;

/** Disposition de l'en-tête : centré, ou en deux parties (le nom et le poste à gauche, les coordonnées à droite). */
public enum EnteteCv {
	CENTRE(""), DEUX_PARTIES(" entete-deux-parties");

	private final String classeCss;

	EnteteCv(String classeCss) {
		this.classeCss = classeCss;
	}

	/** Classe ajoutée au CV, précédée d'une espace ; vide pour l'en-tête centré. */
	String classeCss() {
		return classeCss;
	}

	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	static EnteteCv depuisJson(String valeur) {
		return valueOf(valeur);
	}
}
