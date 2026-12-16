package fr.miage.suivicandidatures.cv;

enum ModeleCv {

	CLASSIQUE(PoliceCv.TINOS, CouleurCv.NOIR),
	MODERNE(PoliceCv.INTER, CouleurCv.BLEU),
	COMPACT(PoliceCv.IBM_PLEX_SANS, CouleurCv.NOIR),
	ELEGANT(PoliceCv.EB_GARAMOND, CouleurCv.MARINE),
	EPURE(PoliceCv.LATO, CouleurCv.ANTHRACITE),
	CHRONOLOGIQUE(PoliceCv.GELASIO, CouleurCv.BLEU);

	private final PoliceCv policeParDefaut;
	private final CouleurCv couleurParDefaut;

	ModeleCv(PoliceCv policeParDefaut, CouleurCv couleurParDefaut) {
		this.policeParDefaut = policeParDefaut;
		this.couleurParDefaut = couleurParDefaut;
	}

	PoliceCv policeParDefaut() {
		return policeParDefaut;
	}

	CouleurCv couleurParDefaut() {
		return couleurParDefaut;
	}

	boolean deuxColonnes() {
		return this == ELEGANT;
	}

	/**
	 * Harvard (le Classique) : séparateur « • », langues et centres d'intérêt regroupés, liens sur leur propre ligne ;
	 * expériences et formations sur deux lignes (intitulé et dates, puis organisme et lieu), dates après le texte.
	 */
	boolean harvard() {
		return this == CLASSIQUE;
	}

	/** Langues et centres d'intérêt dans une même section finale, avec des libellés en gras (comme Harvard). */
	boolean languesAvecInterets() {
		return harvard();
	}

	/** Entre deux éléments d'une même ligne (contacts, langues, entreprise…). */
	String separateur() {
		return harvard() ? " • " : " · ";
	}
}
