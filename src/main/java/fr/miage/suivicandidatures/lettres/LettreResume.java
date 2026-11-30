package fr.miage.suivicandidatures.lettres;

import java.time.Instant;

import fr.miage.suivicandidatures.candidatures.Candidature;

/** Une ligne de « Mes lettres » : la candidature, l'objet, l'accroche (en aperçu) et la longueur. */
record LettreResume(Long candidatureId, String intitule, String entreprise, String objet, String accroche, int mots,
		Instant dateModification) {

	static LettreResume de(LettreMotivation lettre, Candidature candidature) {
		ContenuLettre contenu = lettre.contenu();
		return new LettreResume(candidature.getId(), candidature.getIntitule(), candidature.getEntreprise(),
				contenu.objet(), contenu.accroche(), contenu.mots(), lettre.getDateModification());
	}
}
