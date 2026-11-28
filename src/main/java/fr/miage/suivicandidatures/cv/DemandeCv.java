package fr.miage.suivicandidatures.cv;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

record DemandeCv(
		@NotBlank(message = "Le titre du CV est obligatoire.") String titre,
		@NotNull(message = "La langue du CV est obligatoire.") LangueCv langue,
		@NotNull(message = "Le modèle du CV est obligatoire.") ModeleCv modele,
		PoliceCv police,
		CouleurCv couleur,
		TailleCv taille,
		InterligneCv interligne,
		@NotNull @Valid ContenuCv contenu,
		Boolean amelioreParIa) {

	DemandeCv(String titre, LangueCv langue, ModeleCv modele, PoliceCv police, CouleurCv couleur,
			TailleCv taille, InterligneCv interligne, ContenuCv contenu) {
		this(titre, langue, modele, police, couleur, taille, interligne, contenu, null);
	}

	PoliceCv policeEffective() {
		return police == null ? modele.policeParDefaut() : police;
	}

	CouleurCv couleurEffective() {
		return couleur == null ? modele.couleurParDefaut() : couleur;
	}

	TailleCv tailleEffective() {
		return taille == null ? TailleCv.NORMALE : taille;
	}

	InterligneCv interligneEffectif() {
		return interligne == null ? InterligneCv.NORMAL : interligne;
	}
}
