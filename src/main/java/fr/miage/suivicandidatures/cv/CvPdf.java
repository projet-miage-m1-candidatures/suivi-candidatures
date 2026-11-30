package fr.miage.suivicandidatures.cv;

import org.springframework.stereotype.Service;

@Service
class CvPdf {

	private final CvHtml html;
	private final MoteurPdf moteur;

	CvPdf(CvHtml html, MoteurPdf moteur) {
		this.html = html;
		this.moteur = moteur;
	}

	byte[] generer(Cv cv) {
		return moteur.generer(html.rendre(cv), cv.getPolice());
	}

	static String nomFichier(Cv cv) {
		return "CV-" + MoteurPdf.nomDeFichier(cv.getContenu().identite().nomComplet(), "Candidat") + ".pdf";
	}
}
