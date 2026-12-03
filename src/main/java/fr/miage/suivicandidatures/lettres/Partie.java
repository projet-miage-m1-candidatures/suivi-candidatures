package fr.miage.suivicandidatures.lettres;

import java.util.Arrays;
import java.util.Locale;

import fr.miage.suivicandidatures.commun.ApiException;
import org.springframework.http.HttpStatus;

/** Une partie de la lettre ; sa clé est utilisée dans l'URL et dans le JSON de l'IA. */
enum Partie {
	OBJET("l'objet : une ligne, sans « Objet : », moins de 120 caractères", 300),
	ACCROCHE("l'accroche : 2 ou 3 phrases qui relient le poste et le parcours du candidat", 2000),
	CORPS("le corps : 2 ou 3 paragraphes séparés par une ligne vide, chacun appuyé sur des faits du CV", 6000),
	CONCLUSION("la conclusion : 2 ou 3 phrases, disponibilité si le CV la donne, et demande d'entretien", 2000),
	POLITESSE("la formule de politesse : une phrase, sans signature", 500);

	private final String consigne;
	private final int longueurMax; // même limite que la colonne et que ContenuLettre

	Partie(String consigne, int longueurMax) {
		this.consigne = consigne;
		this.longueurMax = longueurMax;
	}

	int longueurMax() {
		return longueurMax;
	}

	String cle() {
		return name().toLowerCase(Locale.ROOT);
	}

	String consigne() {
		return consigne;
	}

	static Partie depuis(String cle) {
		return Arrays.stream(values()).filter(p -> p.cle().equals(cle)).findFirst()
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Partie de lettre inconnue : " + cle + "."));
	}
}
