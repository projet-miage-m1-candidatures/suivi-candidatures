package fr.miage.suivicandidatures.offres;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Supplier;

/**
 * Point d'entrée pour lire une offre enregistrée.
 * Utilisé par l'API de cette feature, et par les autres features (analyse du CV, suivi des candidatures).
 */
@Service
@Transactional(readOnly = true)
public class OffreService {

    private final OffreRepository offreRepository;
    private final CandidatCourant candidatCourant;

    public OffreService(OffreRepository offreRepository, CandidatCourant candidatCourant) {
        this.offreRepository = offreRepository;
        this.candidatCourant = candidatCourant;
    }

    public OffreDetail trouver(Long id) {
        return OffreDetail.depuis(trouverPour(id, candidatCourant::id));
    }

    /**
     * L'offre telle que la voit ce candidat. Pour un traitement en arrière-plan : la session n'y est pas lisible, on
     * passe donc le candidat de la requête qui l'a lancé.
     */
    public OffreDetail trouverPour(Long id, Long candidat) {
        return OffreDetail.depuis(trouverPour(id, () -> candidat));
    }

    Offre trouverPour(Long id, Supplier<Long> candidat) {
        return offreRepository.findById(id)
                .filter(offre -> offre.accessiblePar(candidat))
                .orElseThrow(() -> new OffreIntrouvableException(id));
    }
}
