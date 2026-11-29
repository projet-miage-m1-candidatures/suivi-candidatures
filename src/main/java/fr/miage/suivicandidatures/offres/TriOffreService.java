package fr.miage.suivicandidatures.offres;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Le tri des offres par le candidat connecté : il garde une offre ou il la passe.
 * <p>
 * Le candidat est toujours celui de la session ({@link CandidatCourant}), jamais un identifiant envoyé par la page :
 * un candidat ne peut donc ni voir ni modifier le tri d'un autre.
 */
@Service
@Transactional
public class TriOffreService {

    private final TriOffreRepository triOffreRepository;
    private final OffreRepository offreRepository;
    private final CandidatCourant candidatCourant;

    public TriOffreService(TriOffreRepository triOffreRepository, OffreRepository offreRepository,
                           CandidatCourant candidatCourant) {
        this.triOffreRepository = triOffreRepository;
        this.offreRepository = offreRepository;
        this.candidatCourant = candidatCourant;
    }

    /** Enregistre le choix du candidat. S'il avait déjà trié cette offre, son choix est remplacé. */
    public TriEnregistre trier(Long offreId, ChoixTri choix) {
        Long candidat = candidatCourant.id();
        Offre offre = offreRepository.findById(offreId).orElseThrow(() -> new OffreIntrouvableException(offreId));
        TriOffre tri = triOffreRepository.findByUtilisateurIdAndOffreId(candidat, offreId)
                .map(existant -> {
                    existant.changerChoix(choix);
                    return existant;
                })
                .orElseGet(() -> triOffreRepository.save(new TriOffre(candidat, offre, choix)));
        return new TriEnregistre(offreId, tri.getChoix());
    }

    /** Annule le choix du candidat sur cette offre (bouton « Annuler »). Ne fait rien s'il n'y en avait pas. */
    public void retirer(Long offreId) {
        triOffreRepository.findByUtilisateurIdAndOffreId(candidatCourant.id(), offreId)
                .ifPresent(triOffreRepository::delete);
    }

    /** Les offres que le candidat a gardées (ou passées), de la plus récente à la plus ancienne. */
    @Transactional(readOnly = true)
    public List<OffreDetail> offres(ChoixTri choix) {
        return triOffreRepository.findByUtilisateurIdAndChoixOrderByDateChoixDesc(candidatCourant.id(), choix).stream()
                .map(tri -> OffreDetail.depuis(tri.getOffre()))
                .toList();
    }

    /** Ce que l'API renvoie après un tri. */
    public record TriEnregistre(Long offreId, ChoixTri choix) {
    }
}
