package fr.miage.suivicandidatures.candidatures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.miage.suivicandidatures.commun.Utilisateur;
import fr.miage.suivicandidatures.commun.UtilisateurRepository;
import fr.miage.suivicandidatures.offres.Offre;
import fr.miage.suivicandidatures.offres.OffreRepository;
import fr.miage.suivicandidatures.offres.SourceOffre;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;

/** Vérifie la table candidature sur la vraie base PostgreSQL (migrations Flyway comprises). */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CandidatureRepositoryTests {

    @Autowired
    private CandidatureRepository candidatures;

    @Autowired
    private PreparationEntretienRepository preparations;

    @Autowired
    private UtilisateurRepository utilisateurs;

    @Autowired
    private OffreRepository offres;

    @PersistenceContext
    private EntityManager entityManager;

    private Long candidatId;
    private Long offreId;

    @BeforeEach
    void preparer() {
        candidatId = utilisateurs.saveAndFlush(new Utilisateur(
                "laura-" + UUID.randomUUID() + "@example.test", "hachage-fictif", "Laura", "Test")).getId();
        offreId = offres.saveAndFlush(Offre.builder(SourceOffre.LIEN, "TEST-" + UUID.randomUUID(),
                "Développeur Java").entreprise("Nordlys").build()).getId();
    }

    private Candidature aPreparer() {
        return new Candidature(candidatId, offreId, "Développeur Java", "Nordlys", "Puteaux", null, null);
    }

    @Test
    void enregistreUneCandidatureAPreparerLieeAUneOffre() {
        Long id = candidatures.saveAndFlush(aPreparer()).getId();
        entityManager.clear();

        Candidature relue = candidatures.findById(id).orElseThrow();
        assertThat(relue.getStatut()).isEqualTo(StatutCandidature.A_PREPARER);
        assertThat(relue.getOffreId()).isEqualTo(offreId);
        assertThat(candidatures.existsByUtilisateurIdAndOffreId(candidatId, offreId)).isTrue();
    }

    @Test
    void refuseDeuxCandidaturesDuMemeCandidatPourLaMemeOffre() {
        candidatures.saveAndFlush(aPreparer());

        assertThatThrownBy(() -> candidatures.saveAndFlush(aPreparer()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void supprimerUneCandidatureSupprimeAussiSaFicheDEntretien() {
        Candidature candidature = aPreparer();
        candidature.appliquerStatut(StatutCandidature.EN_ATTENTE, null);
        candidature.appliquerStatut(StatutCandidature.ENTRETIEN, null);
        Long id = candidatures.saveAndFlush(candidature).getId();
        PreparationEntretien fiche = new PreparationEntretien(id);
        fiche.remplacer("## L'entreprise en bref", "faux");
        preparations.saveAndFlush(fiche);
        entityManager.clear();

        candidatures.delete(candidatures.findById(id).orElseThrow());
        candidatures.flush();
        entityManager.clear();

        assertThat(candidatures.findById(id)).isEmpty();
        assertThat(preparations.findByCandidatureId(id)).isEmpty();
    }
}
