package fr.miage.suivicandidatures.lettres;

import jakarta.validation.Valid;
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

	/** Police, couleur, taille et interligne ; null suit le CV. */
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
