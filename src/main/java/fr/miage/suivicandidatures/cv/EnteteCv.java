package fr.miage.suivicandidatures.cv;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * Disposition de l'en-tête : centré ; en deux parties (le nom et le poste à gauche, les coordonnées à droite) ;
 * ou complet, aligné à gauche, à côté de la photo du CV (à gauche ou à droite).
 */
public enum EnteteCv {
	CENTRE(""), DEUX_PARTIES(" entete-deux-parties"),
	PHOTO_GAUCHE(" entete-photo photo-gauche"), PHOTO_DROITE(" entete-photo photo-droite");

	private final String classeCss;

	EnteteCv(String classeCss) {
		this.classeCss = classeCss;
	}

	/** Classe ajoutée au CV, précédée d'une espace ; vide pour l'en-tête centré. */
	String classeCss() {
		return classeCss;
	}

	boolean avecPhoto() {
		return this == PHOTO_GAUCHE || this == PHOTO_DROITE;
	}

	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	static EnteteCv depuisJson(String valeur) {
		return valueOf(valeur);
	}
}
