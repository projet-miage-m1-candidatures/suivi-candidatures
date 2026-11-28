package fr.miage.suivicandidatures.offres;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.net.URI;

/**
 * Importe une offre vue sur un autre site à partir de son lien, puis la garde pour le candidat connecté.
 * <p>
 * Étapes : vérifier le lien (sécurité), réutiliser l'offre si ce lien a déjà été importé, sinon télécharger la page
 * et lire ses informations. Si la page est inaccessible (LinkedIn, Indeed… bloquent souvent), l'offre est créée
 * avec le lien seul : le candidat ne perd pas l'offre.
 */
@Service
public class ImportOffreService {

    static final int TAILLE_TEXTE_COURT = 255;
    static final int TAILLE_TYPE_CONTRAT = 100;

    private final VerificateurLien verificateurLien;
    private final TelechargeurPage telechargeurPage;
    private final OffreRepository offreRepository;
    private final TriOffreService triOffreService;

    public ImportOffreService(VerificateurLien verificateurLien, TelechargeurPage telechargeurPage,
                              OffreRepository offreRepository, TriOffreService triOffreService) {
        this.verificateurLien = verificateurLien;
        this.telechargeurPage = telechargeurPage;
        this.offreRepository = offreRepository;
        this.triOffreService = triOffreService;
    }

    /**
     * Pas de transaction autour du téléchargement : il peut durer plusieurs secondes, et on ne bloque pas une
     * connexion à la base pendant ce temps. Chaque écriture a sa propre transaction.
     */
    public OffreDetail importer(String lien) {
        URI adresse = verificateurLien.verifier(lien);
        String idExterne = adresse.toString();
        Offre offre = offreRepository.findBySourceAndIdExterne(SourceOffre.LIEN, idExterne)
                .orElseGet(() -> enregistrer(creer(adresse, idExterne)));
        triOffreService.trier(offre.getId(), ChoixTri.GARDEE);
        return OffreDetail.depuis(offre);
    }

    /** Si quelqu'un a importé le même lien au même moment, on réutilise son offre au lieu d'échouer. */
    private Offre enregistrer(Offre nouvelle) {
        try {
            return offreRepository.saveAndFlush(nouvelle);
        } catch (DataIntegrityViolationException e) {
            return offreRepository.findBySourceAndIdExterne(SourceOffre.LIEN, nouvelle.getIdExterne()).orElseThrow(() -> e);
        }
    }

    private Offre creer(URI adresse, String idExterne) {
        ExtracteurOffre.InfosOffre infos = telechargeurPage.telecharger(adresse)
                .map(html -> ExtracteurOffre.extraire(html, adresse))
                .orElseGet(() -> ExtracteurOffre.lienSeul(adresse));
        return Offre.builder(SourceOffre.LIEN, idExterne, tronquer(infos.titre(), TAILLE_TEXTE_COURT))
                .url(idExterne)
                .entreprise(tronquer(infos.entreprise(), TAILLE_TEXTE_COURT))
                .lieu(tronquer(infos.lieu(), TAILLE_TEXTE_COURT))
                .typeContrat(tronquer(infos.typeContrat(), TAILLE_TYPE_CONTRAT))
                .description(infos.description())
                .datePublication(infos.datePublication())
                .build();
    }

    private static String tronquer(String valeur, int tailleMax) {
        return valeur == null || valeur.length() <= tailleMax ? valeur : valeur.substring(0, tailleMax);
    }
}
