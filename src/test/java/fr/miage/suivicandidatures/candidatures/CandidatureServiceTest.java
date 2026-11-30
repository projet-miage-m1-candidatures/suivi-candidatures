package fr.miage.suivicandidatures.candidatures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.commun.CandidatCourant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

class CandidatureServiceTest {

    private static final long CANDIDAT = 7L;

    private final CandidatureRepository repository = mock(CandidatureRepository.class);
    private final CandidatCourant candidatCourant = mock(CandidatCourant.class);
    private final CandidatureService service = new CandidatureService(repository, candidatCourant);

    @BeforeEach
    void preparer() {
        when(candidatCourant.id()).thenReturn(CANDIDAT);
        when(repository.saveAndFlush(any())).thenAnswer(appel -> appel.getArgument(0));
    }

    private static CreerCandidatureRequest demande(Long offreId) {
        return new CreerCandidatureRequest(offreId, " Développeur Java ", "Nordlys", "Puteaux", null, " ");
    }

    @Test
    void creeUneCandidatureAPreparerLieeALOffreChoisie() {
        Candidature creee = service.creer(demande(42L));

        assertEquals(StatutCandidature.A_PREPARER, creee.getStatut());
        assertEquals(42L, creee.getOffreId());
        assertEquals(CANDIDAT, creee.getUtilisateurId());
        assertEquals("Développeur Java", creee.getIntitule());
        assertEquals(null, creee.getDescriptionOffre());
    }

    @Test
    void refuseUneSecondeCandidaturePourLaMemeOffre() {
        when(repository.existsByUtilisateurIdAndOffreId(CANDIDAT, 42L)).thenReturn(true);

        ApiException erreur = assertThrows(ApiException.class, () -> service.creer(demande(42L)));

        assertEquals(HttpStatus.CONFLICT, erreur.getStatut());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void jaiPostulePasseLaCandidatureEnAttente() {
        Candidature candidature = new Candidature(CANDIDAT, 42L, "Développeur Java", "Nordlys", null, null, null);
        when(repository.findByIdAndUtilisateurId(1L, CANDIDAT)).thenReturn(Optional.of(candidature));
        when(repository.save(any())).thenAnswer(appel -> appel.getArgument(0));

        assertEquals(StatutCandidature.EN_ATTENTE,
                service.changerStatut(1L, StatutCandidature.EN_ATTENTE, null).getStatut());
    }

    @Test
    void jaiPostuleGardeLaDateDAjoutEtDateLEnvoi() {
        Candidature candidature = new Candidature(CANDIDAT, 42L, "Développeur Java", "Nordlys", null, null, null);
        ReflectionTestUtils.setField(candidature, "dateAjout", LocalDate.of(2026, 11, 20));
        when(repository.findByIdAndUtilisateurId(1L, CANDIDAT)).thenReturn(Optional.of(candidature));
        when(repository.save(any())).thenAnswer(appel -> appel.getArgument(0));

        Candidature envoyee = service.changerStatut(1L, StatutCandidature.EN_ATTENTE, null);

        assertEquals(LocalDate.of(2026, 11, 20), envoyee.getDateAjout());
        assertEquals(LocalDate.now(), envoyee.getDateCandidature());
    }

    @Test
    void neSupprimePasLaCandidatureDUnAutreCandidat() {
        when(repository.findByIdAndUtilisateurId(1L, CANDIDAT)).thenReturn(Optional.empty());

        ApiException erreur = assertThrows(ApiException.class, () -> service.supprimer(1L));

        assertEquals(HttpStatus.NOT_FOUND, erreur.getStatut());
        verify(repository, never()).delete(any());
    }
}
