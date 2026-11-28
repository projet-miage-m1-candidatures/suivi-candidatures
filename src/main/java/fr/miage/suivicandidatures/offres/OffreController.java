package fr.miage.suivicandidatures.offres;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/v1/offres")
public class OffreController {

    private final OffreService offreService;
    private final RechercheOffresService rechercheOffresService;

    public OffreController(OffreService offreService, RechercheOffresService rechercheOffresService) {
        this.offreService = offreService;
        this.rechercheOffresService = rechercheOffresService;
    }

    /** Détail d'une offre enregistrée. Répond 404 si elle n'existe pas. */
    @GetMapping("/{id}")
    public OffreDetail trouver(@PathVariable Long id) {
        return offreService.trouver(id);
    }

    /**
     * Cherche des offres d'alternance. Tous les paramètres sont facultatifs.
     * Exemple : {@code /api/v1/offres/recherche?motsCles=data analyst&metier=DATA&departement=92}.
     * Répond 400 si le métier est inconnu, si le département n'est pas un numéro valide ou si les mots-clés sont trop longs.
     */
    @GetMapping("/recherche")
    public List<OffreDetail> rechercher(
            @RequestParam(required = false)
            @Size(max = 100, message = "Les mots-clés ne doivent pas dépasser 100 caractères")
            String motsCles,
            @RequestParam(required = false) MetierRecherche metier,
            @RequestParam(required = false)
            @Pattern(regexp = "\\d{2,3}|2A|2B", message = "Le département doit être un numéro, par exemple 92")
            String departement) {
        return rechercheOffresService.rechercher(new CriteresRecherche(motsCles, metier, departement));
    }

    /** Les métiers proposés dans le filtre de recherche, pour remplir la liste déroulante de la page. */
    @GetMapping("/metiers")
    public List<Metier> metiers() {
        return Arrays.stream(MetierRecherche.values())
                .map(metier -> new Metier(metier.name(), metier.getLibelle()))
                .toList();
    }

    /** Un choix de la liste déroulante : le code envoyé à l'API et le texte affiché. */
    public record Metier(String code, String libelle) {
    }
}
