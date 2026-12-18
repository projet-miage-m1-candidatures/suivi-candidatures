package fr.miage.suivicandidatures.cv;

import java.io.IOException;
import java.time.Duration;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import fr.miage.suivicandidatures.cv.CvController.ReponseCv;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Photo d'un CV : envoyée et retirée depuis l'aperçu (photo-cv.js), affichée par l'aperçu et le PDF. Son adresse
 * porte sa version (ReponseCv.photo) : le navigateur peut la garder en cache, une nouvelle photo change d'adresse.
 */
@RestController
@RequestMapping(CvController.CHEMIN + "/{id}/photo")
class PhotoCvController {

	private final CvService service;
	private final CandidatCourant candidatCourant;

	PhotoCvController(CvService service, CandidatCourant candidatCourant) {
		this.service = service;
		this.candidatCourant = candidatCourant;
	}

	@GetMapping
	ResponseEntity<byte[]> lire(@PathVariable Long id) {
		return service.photo(candidatCourant.id(), id)
				.map(image -> ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
						.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate()).body(image))
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce CV n'a pas de photo."));
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ReponseCv changer(@PathVariable Long id, @RequestPart("photo") MultipartFile photo) throws IOException {
		Long candidat = candidatCourant.id();
		if (photo.getSize() > PhotoCv.TAILLE_MAX_OCTETS) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, PhotoCv.MESSAGE_INVALIDE);
		}
		return ReponseCv.depuis(service.changerPhoto(candidat, id, photo.getBytes()));
	}

	@DeleteMapping
	ReponseCv retirer(@PathVariable Long id) {
		return ReponseCv.depuis(service.retirerPhoto(candidatCourant.id(), id));
	}

	@ExceptionHandler(ResponseStatusException.class)
	ProblemDetail erreurMetier(ResponseStatusException erreur) {
		return erreur.getBody();
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	ProblemDetail photoTropLourde() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, PhotoCv.MESSAGE_INVALIDE);
	}

	@ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
	ProblemDetail photoManquante() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Joignez une photo dans le champ « photo ».");
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ProblemDetail identifiantInvalide() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "L'identifiant du CV doit être un entier.");
	}
}
