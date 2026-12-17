package fr.miage.suivicandidatures.lettres;

import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lettre de motivation d'une candidature : une seule par candidature. */
@RestController
@RequestMapping("/api/v1/candidatures/{id}/lettre")
class LettreController {

	private final LettreService service;

	LettreController(LettreService service) {
		this.service = service;
	}

	/** La lettre enregistrée, sans appel à l'IA ; 204 s'il n'y en a pas encore. */
	@GetMapping
	ResponseEntity<LettreResponse> lire(@PathVariable Long id) {
		return service.lire(id).map(lettre -> ResponseEntity.ok(LettreResponse.de(lettre)))
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

	/** La lettre en PDF, avec la mise en forme choisie (sinon celle du CV) ; 409 tant qu'elle n'est pas rédigée. */
	@GetMapping("/pdf")
	ResponseEntity<byte[]> telechargerPdf(@PathVariable Long id) {
		LettrePdf.Fichier fichier = service.pdf(id);
		ContentDisposition disposition = ContentDisposition.attachment().filename(fichier.nom()).build();
		return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
				.body(fichier.contenu());
	}

	/** La lettre et le CV de la dernière analyse dans un ZIP ; 409 tant que la lettre n'est pas rédigée. */
	@GetMapping("/archive")
	ResponseEntity<byte[]> telechargerArchive(@PathVariable Long id) {
		LettrePdf.Fichier archive = service.archive(id);
		ContentDisposition disposition = ContentDisposition.attachment().filename(archive.nom()).build();
		return ResponseEntity.ok().contentType(MediaType.parseMediaType("application/zip"))
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
				.body(archive.contenu());
	}

	/** La même feuille en HTML, pour la vignette de « Mes lettres » ; 409 tant que la lettre n'est pas rédigée. */
	@GetMapping(value = "/apercu", produces = MediaType.TEXT_HTML_VALUE)
	String apercu(@PathVariable Long id) {
		return service.apercu(id);
	}

	/** L'IA rédige toute la lettre à partir de la dernière analyse (409 s'il n'y en a pas). */
	@PostMapping
	LettreResponse generer(@PathVariable Long id) {
		return LettreResponse.de(service.generer(id));
	}

	/** L'IA réécrit une seule partie : objet, accroche, corps, conclusion ou politesse. */
	@PostMapping("/{partie}")
	LettreResponse regenerer(@PathVariable Long id, @PathVariable String partie) {
		return LettreResponse.de(service.regenerer(id, Partie.depuis(partie)));
	}

	/** Police, couleur, taille et interligne ; null suit le CV (la taille : 11 points). */
	@PutMapping("/mise-en-forme")
	LettreResponse mettreEnForme(@PathVariable Long id, @RequestBody MiseEnForme miseEnForme) {
		return LettreResponse.de(service.mettreEnForme(id, miseEnForme));
	}

	/** Texte modifié (ou écrit sans l'IA) par le candidat. */
	@PutMapping
	LettreResponse enregistrer(@PathVariable Long id, @Valid @RequestBody ContenuLettre contenu) {
		return LettreResponse.de(service.enregistrer(id, contenu));
	}
}
