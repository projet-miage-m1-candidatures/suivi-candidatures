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

    Offre trouverPour(Long id, Supplier<Long> candidat) {
        return offreRepository.findById(id)
                .filter(offre -> offre.accessiblePar(candidat))
                .orElseThrow(() -> new OffreIntrouvableException(id));
    }
}
