package fr.miage.suivicandidatures.cv;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import fr.miage.suivicandidatures.commun.Travaux;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping(CvController.CHEMIN)
class CvController {

	static final String CHEMIN = "/api/v1/cv";

	private final CvService service;
	private final CandidatCourant candidatCourant;
	private final CvPdf pdf;
	private final ImportCvService importCv;
	private final AmeliorationsCv ameliorations;
	private final TravauxAmeliorations travaux;

	CvController(CvService service, CandidatCourant candidatCourant, CvPdf pdf, ImportCvService importCv,
			AmeliorationsCv ameliorations, TravauxAmeliorations travaux) {
		this.service = service;
		this.candidatCourant = candidatCourant;
		this.pdf = pdf;
		this.importCv = importCv;
		this.ameliorations = ameliorations;
		this.travaux = travaux;
	}

	@GetMapping
	List<ReponseCv> lister() {
		return service.lister(candidatCourant.id()).stream().map(ReponseCv::depuis).toList();
	}

	@PostMapping
	ResponseEntity<ReponseCv> creer(@Valid @RequestBody DemandeCv demande) {
		return reponseCreation(service.creer(candidatCourant.id(), demande));
	}

	@PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ReponseImportCv importer(@RequestPart("fichier") MultipartFile fichier) {
		candidatCourant.id();
		return importCv.importer(fichier);
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	ProblemDetail fichierTropGros() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, FichierImportCv.MESSAGE_TAILLE_MAX);
	}

	@ExceptionHandler({MissingServletRequestPartException.class, MultipartException.class})
	ProblemDetail fichierManquant() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Joignez un CV dans le champ « fichier ».");
	}

	@GetMapping("/{id}")
	ReponseCv lire(@PathVariable Long id) {
		return ReponseCv.depuis(service.lire(candidatCourant.id(), id));
	}

	@PostMapping("/{id}/ameliorations")
	AmeliorationsCv.Propositions proposerAmeliorations(@PathVariable Long id,
			@RequestParam(defaultValue = "false") boolean enUnClic) {
		return ameliorations.proposer(service.lire(candidatCourant.id(), id), enUnClic);
	}

	/** Même relecture, lancée en arrière-plan : le navigateur la suit avec {@link #suivreAmeliorations}. */
	@PostMapping("/{id}/ameliorations/travaux")
	@ResponseStatus(HttpStatus.ACCEPTED)
	Map<String, UUID> lancerAmeliorations(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean enUnClic,
			@RequestParam(defaultValue = "false") boolean chiffres) {
		Long candidat = candidatCourant.id();
		Cv cv = service.lire(candidat, id); // CV introuvable : 404 tout de suite, pas un travail en échec
		return Map.of("id", travaux.lancer(candidat, () -> ameliorations.proposer(cv, enUnClic, chiffres)));
	}

	@GetMapping("/ameliorations/travaux/{travail}")
	Travaux.Etat<AmeliorationsCv.Propositions> suivreAmeliorations(@PathVariable UUID travail) {
		return travaux.lire(candidatCourant.id(), travail);
	}

	@PostMapping("/{id}/ameliorations/reformuler")
	AmeliorationsCv.Reformulation reformuler(@PathVariable Long id,
			@Valid @RequestBody AmeliorationsCv.DemandeReformulation demande) {
		return ameliorations.reformuler(service.lire(candidatCourant.id(), id), demande);
	}

	@PostMapping("/{id}/ameliorations/integrer")
	AmeliorationsCv.Reformulation integrer(@PathVariable Long id,
			@Valid @RequestBody AmeliorationsCv.DemandeIntegration demande) {
		return ameliorations.integrer(service.lire(candidatCourant.id(), id), demande);
	}

	/**
	 * Atelier CV : une proposition prête pour une exigence de l'offre que le CV ne prouve pas encore. 204 : aucune
	 * expérience du CV ne relève du domaine demandé.
	 */
	@PostMapping("/{id}/ameliorations/exigence")
	ResponseEntity<AmeliorationsCv.Proposition> proposerPourExigence(@PathVariable Long id,
			@Valid @RequestBody AmeliorationsCv.DemandeExigence demande) {
		return ameliorations.proposerPourExigence(service.lire(candidatCourant.id(), id), demande)
				.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}

	@GetMapping("/{id}/pdf")
	ResponseEntity<byte[]> telechargerPdf(@PathVariable Long id) {
		Cv cv = service.lire(candidatCourant.id(), id);
		ContentDisposition disposition = ContentDisposition.attachment().filename(CvPdf.nomFichier(cv)).build();
		return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
				.body(pdf.generer(cv));
	}

	@PutMapping("/{id}")
	ReponseCv enregistrer(@PathVariable Long id, @Valid @RequestBody DemandeCv demande) {
		return ReponseCv.depuis(service.enregistrer(candidatCourant.id(), id, demande));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void supprimer(@PathVariable Long id) {
		service.supprimer(candidatCourant.id(), id);
	}

	@PostMapping("/{id}/copie")
	ResponseEntity<ReponseCv> dupliquer(@PathVariable Long id) {
		return reponseCreation(service.dupliquer(candidatCourant.id(), id));
	}

	@ExceptionHandler(ResponseStatusException.class)
	ProblemDetail erreurMetier(ResponseStatusException erreur) {
		return erreur.getBody();
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail demandeInvalide(MethodArgumentNotValidException erreur) {
		String detail = erreur.getBindingResult().getFieldErrors().stream()
				.map(CvController::messageValidation)
				.map(message -> message.endsWith(".") ? message : message + ".")
				.distinct()
				.sorted()
				.collect(Collectors.joining(" "));
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
	}

	private static String messageValidation(FieldError champ) {
		if (!champ.contains(ConstraintViolation.class)) {
			return champ.getDefaultMessage();
		}
		ConstraintViolation<?> violation = champ.unwrap(ConstraintViolation.class);
		if (!(violation.getConstraintDescriptor().getAnnotation() instanceof Pattern motif)
				|| !DatesCv.ANNEE_MOIS.equals(motif.regexp())) {
			return champ.getDefaultMessage();
		}
		String element = switch (violation.getLeafBean()) {
			case ContenuCv.Experience experience -> libelle("Expérience", experience.poste(), violation);
			case ContenuCv.Formation formation -> libelle("Formation", formation.diplome(), violation);
			case ContenuCv.Projet projet -> libelle("Projet", projet.titre(), violation);
			case ContenuCv.Certification certification -> libelle("Certification", certification.nom(), violation);
			case null, default -> null;
		};
		if (element == null) {
			return champ.getDefaultMessage();
		}
		String date = champ.getField().endsWith(".debut") ? "date de début"
				: champ.getField().endsWith(".fin") ? "date de fin" : "date";
		return "%s : la %s \"%s\" n'est pas valide. Choisissez un mois et une année."
				.formatted(element, date, violation.getInvalidValue());
	}

	private static String libelle(String type, String titre, ConstraintViolation<?> violation) {
		String nom = ContenuCv.sansEspacesAuxBords(titre);
		if (!nom.isEmpty()) {
			return type + " \"" + nom + "\"";
		}
		for (var noeud : violation.getPropertyPath()) {
			Integer indice = noeud.getIndex();
			if (indice != null) {
				return type + " n°" + (indice + 1);
			}
		}
		return type;
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ProblemDetail corpsInvalide() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
				"Le corps doit contenir un CV JSON valide avec une langue, un modèle, une police, une couleur, "
						+ "une taille, un interligne et un en-tête autorisés.");
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ProblemDetail identifiantInvalide() {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "L'identifiant du CV doit être un entier.");
	}

	private static ResponseEntity<ReponseCv> reponseCreation(Cv cv) {
		return ResponseEntity.created(URI.create(CHEMIN + "/" + cv.getId())).body(ReponseCv.depuis(cv));
	}

	/** photo : l'adresse de la photo du CV, avec sa version (PhotoCvController) ; null sans photo. */
	record ReponseCv(Long id, String titre, LangueCv langue, ModeleCv modele, PoliceCv police,
			CouleurCv couleur, TailleCv taille, InterligneCv interligne, EnteteCv entete, String photo,
			List<String> ordreSections, Instant dateCreation, Instant dateModification, Instant dateAmeliorationIa,
			Long candidatureId, Long cvOrigineId, ContenuCv contenu) {

		static ReponseCv depuis(Cv cv) {
			String photo = cv.getDatePhoto() == null ? null
					: CHEMIN + "/" + cv.getId() + "/photo?v=" + cv.getDatePhoto().toEpochMilli();
			return new ReponseCv(cv.getId(), cv.getTitre(), cv.getLangue(), cv.getModele(), cv.getPolice(),
					cv.getCouleur(), cv.getTaille(), cv.getInterligne(), cv.getEntete(), photo, cv.getOrdreSections(),
					cv.getDateCreation(), cv.getDateModification(), cv.getDateAmeliorationIa(), cv.getCandidatureId(),
					cv.getCvOrigineId(), cv.getContenu());
		}
	}
}
