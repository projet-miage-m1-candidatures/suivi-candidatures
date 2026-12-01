package fr.miage.suivicandidatures.offres;

import fr.miage.suivicandidatures.commun.CandidatCourant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.UUID;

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
    private final CandidatCourant candidatCourant;

    public ImportOffreService(VerificateurLien verificateurLien, TelechargeurPage telechargeurPage,
                              OffreRepository offreRepository, TriOffreService triOffreService,
                              CandidatCourant candidatCourant) {
        this.verificateurLien = verificateurLien;
        this.telechargeurPage = telechargeurPage;
        this.offreRepository = offreRepository;
        this.triOffreService = triOffreService;
        this.candidatCourant = candidatCourant;
    }

    /**
     * Pas de transaction autour du téléchargement : il peut durer plusieurs secondes, et on ne bloque pas une
     * connexion à la base pendant ce temps. Chaque écriture a sa propre transaction.
     */
    public OffreDetail importer(String lien, boolean descriptionRequise) {
        URI adresse = verificateurLien.verifier(lien);
        String idExterne = adresse.toString();
        Offre offre = offreRepository.findBySourceAndIdExterne(SourceOffre.LIEN, idExterne)
                .orElseGet(() -> enregistrer(creer(adresse, idExterne, descriptionRequise)));
        verifierDescription(offre.getDescription(), descriptionRequise);
        triOffreService.trier(offre.getId(), ChoixTri.GARDEE);
        return OffreDetail.depuis(offre);
    }

    @Transactional
    public OffreDetail saisir(String titre, String entreprise, String lieu, String url, String description) {
        String lien = url == null || url.isBlank() ? null : verificateurLien.verifierPourAffichage(url).toString();
        Offre offre = offreRepository.save(Offre.builder(SourceOffre.MANUELLE, UUID.randomUUID().toString(), titre)
                .proprietaire(candidatCourant.id())
                .entreprise(entreprise.strip())
                .lieu(lieu == null || lieu.isBlank() ? null : lieu.strip())
                .description(description.strip())
                .url(lien)
                .build());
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

    private Offre creer(URI adresse, String idExterne, boolean descriptionRequise) {
        ExtracteurOffre.InfosOffre infos = telechargeurPage.telecharger(adresse)
                .map(html -> ExtracteurOffre.extraire(html, adresse))
                .orElseGet(() -> ExtracteurOffre.lienSeul(adresse));
        verifierDescription(infos.description(), descriptionRequise);
        return Offre.builder(SourceOffre.LIEN, idExterne, tronquer(infos.titre(), TAILLE_TEXTE_COURT))
                .url(idExterne)
                .entreprise(tronquer(infos.entreprise(), TAILLE_TEXTE_COURT))
                .lieu(tronquer(infos.lieu(), TAILLE_TEXTE_COURT))
                .typeContrat(tronquer(infos.typeContrat(), TAILLE_TYPE_CONTRAT))
                .description(infos.description())
                .datePublication(infos.datePublication())
                .build();
    }

    private static void verifierDescription(String description, boolean requise) {
        if (requise && (description == null || description.isBlank())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Le texte de l'annonce n'a pas pu être récupéré.");
        }
    }

    private static String tronquer(String valeur, int tailleMax) {
        return valeur == null || valeur.length() <= tailleMax ? valeur : valeur.substring(0, tailleMax);
    }
}
