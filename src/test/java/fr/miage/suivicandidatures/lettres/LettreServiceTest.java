package fr.miage.suivicandidatures.lettres;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import fr.miage.suivicandidatures.analyses.AnalysePourLettre;
import fr.miage.suivicandidatures.analyses.AnalysePourLettre.Source;
import fr.miage.suivicandidatures.candidatures.Candidature;
import fr.miage.suivicandidatures.candidatures.CandidatureService;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import fr.miage.suivicandidatures.cv.CvPourLettre;
import fr.miage.suivicandidatures.cv.PoliceCv;
import fr.miage.suivicandidatures.cv.TailleCv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

/** L'IA est remplacée par une lambda : aucun appel réseau, aucun crédit consommé. */
class LettreServiceTest {

	private static final String LETTRE = """
			{"objet":"Candidature : alternance Développeur Java","accroche":"Votre offre rejoint mon projet.",
			"corps":"Chez Nordlys, j'ai automatisé un chargement.\\n\\nJe veux approfondir Spring Boot.",
			"conclusion":"Je suis disponible pour un entretien.","politesse":"Veuillez agréer mes salutations distinguées."}
			""";
	private static final AssistantIa INTERDIT = (consignes, demande) -> {
		throw new AssertionError("l'IA ne doit pas être appelée");
	};

	private final CandidatureService candidatures = mock(CandidatureService.class);
	private final LettreMotivationRepository lettres = mock(LettreMotivationRepository.class);
	private final AnalysePourLettre analyses = mock(AnalysePourLettre.class);
	private final LettrePdf pdf = mock(LettrePdf.class);
	private final CvPourLettre cvs = mock(CvPourLettre.class);
	private final JsonMapper json = JsonMapper.builder().build();
	private final Source source = new Source(42L, 5L, "CV Java", "FR", "{\"profil\":\"Java <b>Spring</b>\"}",
			"Alternance Java chez Nordlys.", List.of("Java"), List.of("Docker"));

	@BeforeEach
	void preparer() {
		Candidature candidature = new Candidature(7L, 59L, "Développeur Java", "Nordlys", "Puteaux", null, null);
		when(candidatures.trouver(1L)).thenReturn(candidature);
		when(lettres.save(any())).thenAnswer(appel -> appel.getArgument(0));
	}

	private LettreService service(AssistantIa assistant) {
		return new LettreService(candidatures, lettres, analyses, assistant, pdf, cvs, json, "openai", "mistral");
	}

	@Test
	void redigeLesCinqPartiesDepuisLaDerniereAnalyse() {
		when(analyses.derniere(7L, 59L, "Développeur Java", "Nordlys")).thenReturn(Optional.of(source));
		when(lettres.findByCandidatureId(1L)).thenReturn(Optional.empty());
		List<String> demandes = new ArrayList<>();

		LettreMotivation lettre = service((consignes, demande) -> {
			demandes.add(demande);
			return LETTRE;
		}).generer(1L);

		ContenuLettre contenu = lettre.contenu();
		assertEquals("Candidature : alternance Développeur Java", contenu.objet());
		assertEquals("Chez Nordlys, j'ai automatisé un chargement.\n\nJe veux approfondir Spring Boot.", contenu.corps());
		assertEquals(42L, lettre.getAnalyseId());
		assertEquals("mistral", lettre.getModele());
		assertTrue(demandes.getFirst().contains("langue=FR"));
		assertTrue(demandes.getFirst().contains("<prouvees>\n[\"Java\"]\n</prouvees>"));
		assertTrue(demandes.getFirst().contains("\\u003cb>Spring"), "le CV ne peut pas ouvrir ou fermer de balise");
	}

	@Test
	void lArchiveContientLeCvDeLaDerniereAnalyseEtLaLettre() throws IOException {
		LettreMotivation lettre = new LettreMotivation(1L);
		when(lettres.findByCandidatureId(1L)).thenReturn(Optional.of(lettre));
		when(pdf.generer(any(), any(), any())).thenReturn(new LettrePdf.Fichier("Lettre-Alex-Nordlys.pdf", new byte[] { 1 }));
		when(analyses.derniere(7L, 59L, "Développeur Java", "Nordlys")).thenReturn(Optional.of(source));
		when(cvs.pdf(7L, 5L)).thenReturn(Optional.of(new CvPourLettre.Pdf("CV-Alex.pdf", new byte[] { 2 })));

		LettrePdf.Fichier archive = service(INTERDIT).archive(1L);

		assertEquals("Candidature-Nordlys.zip", archive.nom());
		List<String> noms = new ArrayList<>();
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive.contenu()))) {
			for (ZipEntry entree = zip.getNextEntry(); entree != null; entree = zip.getNextEntry()) {
				noms.add(entree.getName());
			}
		}
		assertEquals(List.of("CV-Alex.pdf", "Lettre-Alex-Nordlys.pdf"), noms);
	}

	@Test
	void refuseDeRedigerSansAnalyse() {
		when(analyses.derniere(any(), any(), any(), any())).thenReturn(Optional.empty());

		ApiException erreur = assertThrows(ApiException.class, () -> service(INTERDIT).generer(1L));

		assertEquals(HttpStatus.CONFLICT, erreur.getStatut());
	}

	@Test
	void redemandeUneFoisSiUnePartieManque() {
		when(analyses.derniere(any(), any(), any(), any())).thenReturn(Optional.of(source));
		when(lettres.findByCandidatureId(1L)).thenReturn(Optional.empty());
		String[] reponses = { "{\"objet\":\"Sans le reste\"}", LETTRE };
		int[] appels = { 0 };

		LettreMotivation lettre = service((consignes, demande) -> reponses[appels[0]++]).generer(1L);

		assertEquals(2, appels[0]);
		assertEquals("Je suis disponible pour un entretien.", lettre.contenu().conclusion());
	}

	@Test
	void abandonneApresDeuxReponsesIllisibles() {
		when(analyses.derniere(any(), any(), any(), any())).thenReturn(Optional.of(source));

		ApiException erreur = assertThrows(ApiException.class, () -> service((c, d) -> "pas du JSON").generer(1L));

		assertEquals(HttpStatus.BAD_GATEWAY, erreur.getStatut());
	}

	@Test
	void regenereUnePartieSansToucherAuxAutres() {
		LettreMotivation existante = new LettreMotivation(1L);
		existante.remplacer(new ContenuLettre("Mon objet", "Mon accroche", "Mon corps", "Ma conclusion", "Ma politesse"));
		when(lettres.findByCandidatureId(1L)).thenReturn(Optional.of(existante));
		when(analyses.derniere(any(), any(), any(), any())).thenReturn(Optional.of(source));

		ContenuLettre apres = service((c, d) -> "{\"accroche\":\"  Nouvelle accroche.  \"}")
				.regenerer(1L, Partie.ACCROCHE).contenu();

		assertEquals(new ContenuLettre("Mon objet", "Nouvelle accroche.", "Mon corps", "Ma conclusion", "Ma politesse"), apres);
	}

	@Test
	void enregistreUneLettreEcriteSansLIa() {
		when(lettres.findByCandidatureId(1L)).thenReturn(Optional.empty());

		LettreMotivation lettre = service(INTERDIT)
				.enregistrer(1L, new ContenuLettre(" Objet ", "Accroche", "Corps", "Conclusion", "Politesse"));

		assertEquals("Objet", lettre.contenu().objet());
		assertNull(lettre.getAnalyseId());
		assertNull(lettre.getModele());
		assertEquals(5, lettre.contenu().mots());
	}

	@Test
	void changeLaMiseEnFormeSansToucherAuTexte() {
		LettreMotivation existante = new LettreMotivation(1L);
		ContenuLettre texte = new ContenuLettre("Objet", "Accroche", "Corps", "Conclusion", "Politesse");
		existante.remplacer(texte);
		when(lettres.findByCandidatureId(1L)).thenReturn(Optional.of(existante));
		MiseEnForme lora = new MiseEnForme(PoliceCv.LORA, null, new TailleCv(12), null);

		LettreMotivation lettre = service(INTERDIT).mettreEnForme(1L, lora);

		assertEquals(lora, lettre.miseEnForme());
		assertEquals(texte, lettre.contenu());
	}

	@Test
	void refuseLaMiseEnFormeAvantLaLettre() {
		when(lettres.findByCandidatureId(1L)).thenReturn(Optional.empty());
		MiseEnForme vide = new MiseEnForme(null, null, null, null);

		ApiException erreur = assertThrows(ApiException.class, () -> service(INTERDIT).mettreEnForme(1L, vide));

		assertEquals(HttpStatus.CONFLICT, erreur.getStatut());
	}

	@Test
	void uneCandidatureDUnAutreCandidatResteIntrouvable() {
		when(candidatures.trouver(2L)).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Candidature 2 introuvable."));

		ApiException erreur = assertThrows(ApiException.class, () -> service(INTERDIT).lire(2L));

		assertEquals(HttpStatus.NOT_FOUND, erreur.getStatut());
	}

	@Test
	void listeLesLettresAvecLeurCandidature() {
		Candidature nordlys = mock(Candidature.class);
		when(nordlys.getId()).thenReturn(1L);
		when(nordlys.getIntitule()).thenReturn("Développeur Java");
		when(nordlys.getEntreprise()).thenReturn("Nordlys");
		when(candidatures.lister(null)).thenReturn(List.of(nordlys));
		LettreMotivation lettre = new LettreMotivation(1L);
		lettre.remplacer(new ContenuLettre("Objet", "Mon accroche", "Corps", "Conclusion", "Politesse"));
		when(lettres.findAllByCandidatureIdInOrderByDateModificationDesc(any())).thenReturn(List.of(lettre));

		List<LettreResume> liste = service(INTERDIT).lister();

		assertEquals(1, liste.size());
		assertEquals("Nordlys", liste.getFirst().entreprise());
		assertEquals("Mon accroche", liste.getFirst().accroche());
		assertEquals(6, liste.getFirst().mots());
	}

	@Test
	void sansCandidatureLaListeEstVideSansInterrogerLesLettres() {
		when(candidatures.lister(null)).thenReturn(List.of());

		assertTrue(service(INTERDIT).lister().isEmpty());
		verifyNoInteractions(lettres);
	}
}
