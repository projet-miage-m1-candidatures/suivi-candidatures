package fr.miage.suivicandidatures.cv;

import fr.miage.suivicandidatures.candidatures.Candidature;
import fr.miage.suivicandidatures.candidatures.CandidatureService;
import fr.miage.suivicandidatures.commun.CandidatCourant;
import fr.miage.suivicandidatures.cv.CvController.ReponseCv;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CV adapté à une candidature : une copie du CV de base que l'atelier modifie, une seule par candidature.
 * Une candidature d'un autre candidat répond 404.
 */
@RestController
@RequestMapping("/api/v1/candidatures/{id}/cv")
class CvAdapteController {

	private final CvService service;
	private final CandidatureService candidatures;
	private final CandidatCourant candidatCourant;

	CvAdapteController(CvService service, CandidatureService candidatures, CandidatCourant candidatCourant) {
		this.service = service;
		this.candidatures = candidatures;
		this.candidatCourant = candidatCourant;
	}

	/** La copie adaptée ; 204 tant qu'il n'y en a pas. */
	@GetMapping
	ResponseEntity<ReponseCv> lire(@PathVariable Long id) {
		candidatures.trouver(id);
		return service.adapte(candidatCourant.id(), id).map(cv -> ResponseEntity.ok(ReponseCv.depuis(cv)))
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	/** Crée la copie à partir de cvId (201), ou renvoie celle qui existe déjà (200) : cvId est alors ignoré. */
	@PutMapping
	ResponseEntity<ReponseCv> adapter(@PathVariable Long id, @Valid @RequestBody DemandeAdaptation demande) {
		Candidature candidature = candidatures.trouver(id);
		Long candidat = candidatCourant.id();
		boolean existait = service.adapte(candidat, id).isPresent();
		Cv cv = service.adapter(candidat, id, candidature.getEntreprise(), demande.cvId());
		return ResponseEntity.status(existait ? HttpStatus.OK : HttpStatus.CREATED).body(ReponseCv.depuis(cv));
	}

	record DemandeAdaptation(@NotNull(message = "Indiquez le CV à adapter.") Long cvId) {
	}
}
