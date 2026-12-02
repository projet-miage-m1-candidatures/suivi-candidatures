package fr.miage.suivicandidatures.analyses;

import fr.miage.suivicandidatures.commun.Travaux;
import org.springframework.stereotype.Component;

/** Analyses lancées en arrière-plan : une analyse appelle l'IA deux fois. Le résultat est l'identifiant du rapport. */
@Component
class TravauxAnalyse extends Travaux<Long> {

	TravauxAnalyse() {
		super("Cette analyse n'existe plus. Relancez-la.", "L'analyse n'a pas pu aboutir. Réessayez dans un instant.");
	}
}
