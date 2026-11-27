package fr.miage.suivicandidatures.offres;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Garder ou passer une offre, et retrouver ses offres gardées. Toutes les routes exigent d'être connecté. */
@RestController
@RequestMapping("/api/v1/offres")
public class TriOffreController {

    private final TriOffreService triOffreService;

    public TriOffreController(TriOffreService triOffreService) {
        this.triOffreService = triOffreService;
    }

    /**
     * Garde ou passe une offre. Exemple de corps : {@code { "offreId": 12, "choix": "GARDEE" }}.
     * Répond 400 si un champ manque ou si le choix est inconnu, 404 si l'offre n'existe pas.
     */
    @PostMapping("/tri")
    public TriOffreService.TriEnregistre trier(@Valid @RequestBody DemandeTri demande) {
        return triOffreService.trier(demande.offreId(), demande.choix());
    }

    /** Annule le tri d'une offre. Répond 204 même si l'offre n'était pas triée. */
    @DeleteMapping("/{id}/tri")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirer(@PathVariable Long id) {
        triOffreService.retirer(id);
    }

    /** Mes offres gardées : {@code GET /api/v1/offres?choix=GARDEE} (ou PASSEE). */
    @GetMapping
    public List<OffreDetail> offres(@RequestParam ChoixTri choix) {
        return triOffreService.offres(choix);
    }

    public record DemandeTri(@NotNull Long offreId, @NotNull ChoixTri choix) {
    }
}
