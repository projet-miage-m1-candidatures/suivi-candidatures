package fr.miage.suivicandidatures.cv;

import org.springframework.stereotype.Service;

@Service
class CvPdf {

	private final CvHtml html;
	private final MoteurPdf moteur;
	private final PhotoCvRepository photos;

	CvPdf(CvHtml html, MoteurPdf moteur, PhotoCvRepository photos) {
		this.html = html;
		this.moteur = moteur;
		this.photos = photos;
	}

	/** La photo n'est lue que si l'en-tête du CV en montre une. */
	byte[] generer(Cv cv) {
		byte[] photo = cv.getEntete().avecPhoto() && cv.getDatePhoto() != null
				? photos.findById(cv.getId()).map(PhotoCv::getImage).orElse(null) : null;
		return moteur.generer(html.rendre(cv, photo), cv.getPolice());
	}

	static String nomFichier(Cv cv) {
		return "CV-" + MoteurPdf.nomDeFichier(cv.getContenu().identite().nomComplet(), "Candidat") + ".pdf";
	}
}
