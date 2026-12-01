package fr.miage.suivicandidatures.lettres;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Page « Mes lettres » : les lettres de toutes les candidatures du candidat connecté. */
@RestController
class MesLettresController {

	private final LettreService service;

	MesLettresController(LettreService service) {
		this.service = service;
	}

	@GetMapping("/api/v1/lettres")
	List<LettreResume> lister() {
		return service.lister();
	}
}
