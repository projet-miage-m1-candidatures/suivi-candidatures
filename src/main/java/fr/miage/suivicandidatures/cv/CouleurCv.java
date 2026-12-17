package fr.miage.suivicandidatures.cv;

public enum CouleurCv {

	NOIR("#1b1f24", "#1b1f24"),
	MARINE("#1f2f4f", "#1b1f24"),
	BLEU_FONCE("#173a78", "#1b1f24"),
	BLEU("#1d4fa8", "#1b1f24"),
	BLEU_CLAIR("#2f6fc6", "#1b1f24"),
	BORDEAUX("#7a1f2b", "#1b1f24"),
	SAPIN("#1f4d3a", "#1b1f24"),
	ANTHRACITE("#2b2f36", "#4a4f57"),
	GRIS_FONCE("#3e444d", "#1b1f24"),
	GRIS_ARDOISE("#4a5568", "#1b1f24"),
	GRIS_MOYEN("#6b717b", "#1b1f24");

	private final String titres;
	private final String texte;

	CouleurCv(String titres, String texte) {
		this.titres = titres;
		this.texte = texte;
	}

	public String titres() {
		return titres;
	}

	public String texte() {
		return texte;
	}
}
