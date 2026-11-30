package fr.miage.suivicandidatures.lettres;

import java.time.Instant;

/**
 * Lettre renvoyée à l'éditeur et au dossier. analyseId : l'analyse dont l'IA est partie (null sinon).
 * miseEnForme : valeurs null = celles du CV.
 */
record LettreResponse(Long candidatureId, String objet, String accroche, String corps, String conclusion,
		String politesse, int mots, MiseEnForme miseEnForme, Long analyseId, String modele, Instant dateCreation,
		Instant dateModification) {

	static LettreResponse de(LettreMotivation lettre) {
		ContenuLettre c = lettre.contenu();
		return new LettreResponse(lettre.getCandidatureId(), c.objet(), c.accroche(), c.corps(), c.conclusion(),
				c.politesse(), c.mots(), lettre.miseEnForme(), lettre.getAnalyseId(), lettre.getModele(),
				lettre.getDateCreation(), lettre.getDateModification());
	}
}
