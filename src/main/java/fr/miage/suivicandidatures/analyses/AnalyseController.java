package fr.miage.suivicandidatures.analyses;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Resume;
import fr.miage.suivicandidatures.commun.CandidatCourant;
import fr.miage.suivicandidatures.commun.Travaux;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analyses")
class AnalyseController {

	private final AnalyseService analyses;
	private final TravauxAnalyse travaux;
	private final CandidatCourant candidatCourant;

	AnalyseController(AnalyseService analyses, TravauxAnalyse travaux, CandidatCourant candidatCourant) {
		this.analyses = analyses;
		this.travaux = travaux;
		this.candidatCourant = candidatCourant;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	RapportAnalyse creer(@Valid @RequestBody DemandeAnalyse demande) {
		return analyses.creer(candidatCourant.id(), demande);
	}

	/** Lance l'analyse en arrière-plan et répond tout de suite : le navigateur suit le travail avec {@link #suivre}. */
	@PostMapping("/travaux")
	@ResponseStatus(HttpStatus.ACCEPTED)
	Map<String, UUID> lancer(@Valid @RequestBody DemandeAnalyse demande) {
		Long candidat = candidatCourant.id();
		return Map.of("id", travaux.lancer(candidat, () -> analyses.creer(candidat, demande).id()));
	}

	@GetMapping("/travaux/{id}")
	Travaux.Etat<Long> suivre(@PathVariable UUID id) {
		return travaux.lire(candidatCourant.id(), id);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail erreurValidation(MethodArgumentNotValidException erreur) {
		String detail = erreur.getFieldErrors().stream().map(FieldError::getDefaultMessage)
				.distinct().sorted().collect(Collectors.joining(" "));
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
	}

	@GetMapping
	List<Resume> lister() {
		return analyses.lister(candidatCourant.id());
	}

	@GetMapping("/{id}")
	RapportAnalyse lire(@PathVariable Long id) {
		return analyses.lire(candidatCourant.id(), id);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void supprimer(@PathVariable Long id) {
		analyses.supprimer(candidatCourant.id(), id);
	}
}
