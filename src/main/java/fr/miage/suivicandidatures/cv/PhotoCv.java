package fr.miage.suivicandidatures.cv;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Photo d'un CV, affichée en rond par les en-têtes avec photo (EnteteCv). Le navigateur la recadre avant l'envoi :
 * un JPEG carré de 400 px (photo-cv.js) ; le serveur vérifie seulement que c'est une vraie image JPEG.
 */
@Entity
@Table(name = "cv_photo")
class PhotoCv {

	static final int TAILLE_MAX_OCTETS = 1024 * 1024;
	static final int COTE_MAX_PIXELS = 1000;
	static final String MESSAGE_INVALIDE = "La photo doit être une image JPEG d'au plus 1 Mo et 1000 pixels de côté.";

	@Id
	@Column(name = "cv_id")
	private Long cvId;

	@Column(nullable = false)
	private byte[] image;

	protected PhotoCv() {
	}

	PhotoCv(Long cvId, byte[] image) {
		this.cvId = cvId;
		this.image = image;
	}

	byte[] getImage() {
		return image;
	}

	void remplacer(byte[] image) {
		this.image = image;
	}

	/**
	 * Refuse ce qui n'est pas une image JPEG lisible, trop lourde ou trop grande. Les dimensions sont lues avant de
	 * décoder l'image : une image immense n'est jamais décodée en mémoire.
	 */
	static byte[] verifier(byte[] image) {
		if (image.length == 0 || image.length > TAILLE_MAX_OCTETS) {
			throw invalide();
		}
		try (ImageInputStream entree = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
			Iterator<ImageReader> lecteurs = ImageIO.getImageReaders(entree);
			if (!lecteurs.hasNext()) {
				throw invalide();
			}
			ImageReader lecteur = lecteurs.next();
			try {
				lecteur.setInput(entree);
				if (!"jpeg".equalsIgnoreCase(lecteur.getFormatName())
						|| lecteur.getWidth(0) > COTE_MAX_PIXELS || lecteur.getHeight(0) > COTE_MAX_PIXELS) {
					throw invalide();
				}
				lecteur.read(0); // une image abîmée est refusée ici, pas au moment de faire le PDF
			} finally {
				lecteur.dispose();
			}
		} catch (IOException | RuntimeException erreur) {
			throw erreur instanceof ResponseStatusException refus ? refus : invalide();
		}
		return image;
	}

	private static ResponseStatusException invalide() {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, MESSAGE_INVALIDE);
	}
}
