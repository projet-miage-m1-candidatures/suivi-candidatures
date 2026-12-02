package fr.miage.suivicandidatures.cv;

import fr.miage.suivicandidatures.commun.Travaux;
import org.springframework.stereotype.Component;

/** Relectures du CV lancées en arrière-plan : sur un CV complet, la réponse de l'IA peut dépasser 30 s. */
@Component
class TravauxAmeliorations extends Travaux<AmeliorationsCv.Propositions> {

	TravauxAmeliorations() {
		super("Cette relecture n'existe plus. Relancez-la.", "L'IA n'a pas pu relire le CV. Réessayez dans un instant.");
	}
}
