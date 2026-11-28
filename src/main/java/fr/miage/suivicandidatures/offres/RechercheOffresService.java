package fr.miage.suivicandidatures.offres;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cherche des offres sur les sites d'offres, puis les enregistre dans la table partagée {@code offre}.
 * <p>
 * Enregistrer les offres trouvées leur donne un identifiant dans notre base : le candidat peut ensuite ouvrir
 * leur détail ({@code offre.html?id=...}), les trier, ou les analyser avec son CV.
 * Une offre déjà connue (même source et même identifiant externe) n'est pas enregistrée une seconde fois.
 */
@Service
public class RechercheOffresService {

    /** Au-delà, la page deviendrait trop longue à parcourir et la base se remplirait inutilement. */
    static final int NOMBRE_MAX_RESULTATS = 100;

    private final List<SourceOffres> sources;
    private final OffreRepository offreRepository;

    public RechercheOffresService(List<SourceOffres> sources, OffreRepository offreRepository) {
        this.sources = sources;
        this.offreRepository = offreRepository;
    }

    @Transactional
    public List<OffreDetail> rechercher(CriteresRecherche criteres) {
        // Une même offre peut revenir deux fois dans les résultats : on garde la première
        Map<String, Offre> sansDoublons = new LinkedHashMap<>();
        for (SourceOffres source : sources) {
            for (Offre offre : source.rechercher(criteres)) {
                sansDoublons.putIfAbsent(offre.getSource() + "|" + offre.getIdExterne(), offre);
            }
        }
        // L'API ne cherche pas par mots-clés : on filtre ici, AVANT d'enregistrer (on n'enregistre que ce qui est montré)
        return sansDoublons.values().stream()
                .filter(criteres::correspond)
                .limit(NOMBRE_MAX_RESULTATS)
                .map(this::enregistrerSiNouvelle)
                .map(OffreDetail::depuis)
                .toList();
    }

    private Offre enregistrerSiNouvelle(Offre offre) {
        return offreRepository.findBySourceAndIdExterne(offre.getSource(), offre.getIdExterne())
                .orElseGet(() -> offreRepository.save(offre));
    }
}
