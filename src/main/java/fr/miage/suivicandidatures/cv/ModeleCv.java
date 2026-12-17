package fr.miage.suivicandidatures.cv;

/**
 * Les modèles du CV : tous de la famille Harvard (Tinos, expériences et formations sur deux lignes, dates à droite après
 * le texte, séparateur « • », langues et centres d'intérêt regroupés). Ils ne diffèrent que par leurs titres de section :
 * centrés ou à gauche, avec un filet dessous, dessus ou sur la ligne (cv-modeles.css). Mêmes modèles : MODELES (cv-rendu.js).
 */
enum ModeleCv {

	/** Titres centrés, un filet gris sous l'en-tête. */
	CLASSIQUE(CouleurCv.NOIR, "modele-classique"),
	SOULIGNE(CouleurCv.BLEU, "modele-classique filet-dessous"),
	SEPARE(CouleurCv.BLEU, "modele-classique filet-dessus"),
	PROLONGE(CouleurCv.BLEU, "modele-classique filet-ligne"),
	CENTRE_SOULIGNE(CouleurCv.BLEU, "modele-classique filet-dessous titres-centres"),
	CENTRE_SEPARE(CouleurCv.BLEU, "modele-classique filet-dessus titres-centres");

	/** Entre deux éléments d'une même ligne (contacts, langues, entreprise…). */
	static final String SEPARATEUR = " • ";

	private final CouleurCv couleurParDefaut;
	private final String classesCss;

	ModeleCv(CouleurCv couleurParDefaut, String classesCss) {
		this.couleurParDefaut = couleurParDefaut;
		this.classesCss = classesCss;
	}

	PoliceCv policeParDefaut() {
		return PoliceCv.TINOS;
	}

	CouleurCv couleurParDefaut() {
		return couleurParDefaut;
	}

	/** Classes de l'article : celles du Classique, plus celles du style de ses titres. */
	String classesCss() {
		return classesCss;
	}
}
