package fr.miage.suivicandidatures.cv;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record DemandeCv(
		@NotBlank(message = "Le titre du CV est obligatoire.") String titre,
		@NotNull(message = "La langue du CV est obligatoire.") LangueCv langue,
		@NotNull(message = "Le modèle du CV est obligatoire.") ModeleCv modele,
		PoliceCv police,
		CouleurCv couleur,
		TailleCv taille,
		InterligneCv interligne,
		@NotNull @Valid ContenuCv contenu,
		Boolean amelioreParIa,
		// Sections après le profil, dans l'ordre voulu ; null : l'ordre actuel du CV (par défaut à la création).
		@Size(max = 7) List<@NotNull @Pattern(regexp = OrdreSections.SECTION, message = "Section du CV inconnue.") String> ordreSections,
		// null : l'en-tête actuel du CV (centré à la création), comme l'ordre des sections.
		EnteteCv entete) {

	DemandeCv(String titre, LangueCv langue, ModeleCv modele, PoliceCv police, CouleurCv couleur,
			TailleCv taille, InterligneCv interligne, ContenuCv contenu) {
		this(titre, langue, modele, police, couleur, taille, interligne, contenu, null, null);
	}

	DemandeCv(String titre, LangueCv langue, ModeleCv modele, PoliceCv police, CouleurCv couleur,
			TailleCv taille, InterligneCv interligne, ContenuCv contenu, Boolean amelioreParIa) {
		this(titre, langue, modele, police, couleur, taille, interligne, contenu, amelioreParIa, null);
	}

	DemandeCv(String titre, LangueCv langue, ModeleCv modele, PoliceCv police, CouleurCv couleur,
			TailleCv taille, InterligneCv interligne, ContenuCv contenu, Boolean amelioreParIa, List<String> ordreSections) {
		this(titre, langue, modele, police, couleur, taille, interligne, contenu, amelioreParIa, ordreSections, null);
	}

	PoliceCv policeEffective() {
		return police == null ? modele.policeParDefaut() : police;
	}

	CouleurCv couleurEffective() {
		return couleur == null ? modele.couleurParDefaut() : couleur;
	}

	TailleCv tailleEffective() {
		return taille == null ? TailleCv.DEFAUT_CV : taille;
	}

	InterligneCv interligneEffectif() {
		return interligne == null ? InterligneCv.NORMAL : interligne;
	}
}
