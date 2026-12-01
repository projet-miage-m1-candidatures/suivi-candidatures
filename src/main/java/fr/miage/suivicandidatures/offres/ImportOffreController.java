package fr.miage.suivicandidatures.offres;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Ajouter une offre vue ailleurs par lien ou par saisie manuelle. */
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
        return importOffreService.importer(demande.url(), Boolean.TRUE.equals(demande.descriptionRequise()));
    }

    @PostMapping("/saisie")
    @ResponseStatus(HttpStatus.CREATED)
    public OffreDetail saisir(@Valid @RequestBody SaisieOffre saisie) {
        return importOffreService.saisir(saisie.titre(), saisie.entreprise(), saisie.lieu(), saisie.url(), saisie.description());
    }

    public record DemandeImport(@NotBlank @Size(max = VerificateurLien.TAILLE_MAX_LIEN) String url,
                                Boolean descriptionRequise) {
    }

    public record SaisieOffre(@NotBlank @Size(max = 200) String titre,
                             @NotBlank @Size(max = 200) String entreprise,
                             @Size(max = 200) String lieu,
                             @Size(max = 1000) String url,
                             @NotBlank @Size(max = 10000) String description) {
    }
}
