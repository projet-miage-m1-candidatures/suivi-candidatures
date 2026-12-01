package fr.miage.suivicandidatures.analyses;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

record DemandeAnalyse(
		@NotNull(message = "Le CV est obligatoire.")
		@Positive(message = "L'identifiant du CV doit être positif.") Long cvId,
		@NotNull(message = "L'offre est obligatoire.") @Valid OffreDemandee offre) {

	record OffreDemandee(
			@Positive(message = "L'identifiant de l'offre doit être positif.") Long offreId,
			@NotBlank(message = "L'intitulé du poste est obligatoire.")
			@Size(max = 200, message = "L'intitulé du poste doit contenir au plus {max} caractères.") String intitule,
			@NotBlank(message = "L'entreprise est obligatoire.")
			@Size(max = 200, message = "L'entreprise doit contenir au plus {max} caractères.") String entreprise,
			@Size(max = 200, message = "Le lieu doit contenir au plus {max} caractères.") String lieu,
			@Size(max = 1000, message = "Le lien de l'offre doit contenir au plus {max} caractères.")
			@Pattern(regexp = "(?i)^(?:https?://.+)?$",
					message = "Le lien de l'offre doit commencer par http:// ou https://.") String url,
			@NotBlank(message = "Le texte de l'offre est obligatoire.")
			@Size(max = 10000, message = "Le texte de l'offre doit contenir au plus {max} caractères.") String texte) {}
}
