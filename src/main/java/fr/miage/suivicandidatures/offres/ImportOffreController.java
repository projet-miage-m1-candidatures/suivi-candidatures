package fr.miage.suivicandidatures.offres;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Importer une offre vue ailleurs, à partir de son lien. Exige d'être connecté. */
@RestController
@RequestMapping("/api/v1/offres")
public class ImportOffreController {

    private final ImportOffreService importOffreService;

    public ImportOffreController(ImportOffreService importOffreService) {
        this.importOffreService = importOffreService;
    }

    /**
     * Importe l'offre et la garde pour le candidat. Exemple de corps : {@code { "url": "https://..." }}.
     * Répond 400 si le lien est invalide ou vise une adresse interne.
     */
    @PostMapping("/import")
    public OffreDetail importer(@Valid @RequestBody DemandeImport demande) {
        return importOffreService.importer(demande.url());
    }

    public record DemandeImport(@NotBlank @Size(max = VerificateurLien.TAILLE_MAX_LIEN) String url) {
    }
}
