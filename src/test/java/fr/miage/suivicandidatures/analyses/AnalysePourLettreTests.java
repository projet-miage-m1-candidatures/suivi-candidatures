package fr.miage.suivicandidatures.analyses;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import fr.miage.suivicandidatures.analyses.AnalyseCvRepository.LigneResume;
import org.junit.jupiter.api.Test;

/** Même règle que le dossier de candidature pour retrouver l'analyse d'une candidature. */
class AnalysePourLettreTests {

	private static LigneResume ligne(Long offreId, String intitule, String entreprise) {
		return new LigneResume() {
			public Long getId() { return 1L; }
			public Instant getDateCreation() { return Instant.EPOCH; }
			public short getScore() { return 50; }
			public Long getCvId() { return 3L; }
			public String getCvTitre() { return "CV"; }
			public Long getOffreId() { return offreId; }
			public String getOffreIntitule() { return intitule; }
			public String getOffreEntreprise() { return entreprise; }
		};
	}

	@Test
	void uneCandidatureLieeAUneOffreRetrouveLAnalyseDeCetteOffre() {
		assertTrue(AnalysePourLettre.correspond(ligne(59L, "Autre titre", "Autre"), 59L, "Data engineer", "Nova"));
		assertFalse(AnalysePourLettre.correspond(ligne(60L, "Data engineer", "Nova"), 59L, "Data engineer", "Nova"));
	}

	@Test
	void uneCandidatureSaisieALaMainSeRetrouveParIntituleEtEntreprise() {
		assertTrue(AnalysePourLettre.correspond(ligne(null, " data Engineer ", "NOVA"), null, "Data engineer", "Nova"));
		assertFalse(AnalysePourLettre.correspond(ligne(null, "Data engineer", "Nordlys"), null, "Data engineer", "Nova"));
	}
}
