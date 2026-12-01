package fr.miage.suivicandidatures.cv;

import static fr.miage.suivicandidatures.cv.ContenuCv.sansEspacesAuxBords;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;

/**
 * Ce que la lettre de motivation reprend du CV : l'en-tête (nom, coordonnées) et la mise en forme.
 * Le CV actuel s'il existe encore ; sinon la copie gardée par l'analyse, avec la mise en forme par défaut.
 */
@Service
public class CvPourLettre {

	private static final ContenuCvJson CONVERTISSEUR = new ContenuCvJson();

	private final CvRepository cvs;
	private final CvPdf pdf;

	CvPourLettre(CvRepository cvs, CvPdf pdf) {
		this.cvs = cvs;
		this.pdf = pdf;
	}

	/** Le PDF du CV, pour l'archive de la candidature ; vide si le CV a été supprimé depuis l'analyse. */
	public Optional<Pdf> pdf(Long candidatId, Long cvId) {
		return (cvId == null ? Optional.<Cv>empty() : cvs.findByIdAndUtilisateurId(cvId, candidatId))
				.map(cv -> new Pdf(CvPdf.nomFichier(cv), pdf.generer(cv)));
	}

	/**
	 * @param cvId           CV de l'analyse (null si inconnu)
	 * @param contenuAnalyse CV au format JSON tel qu'il était lors de l'analyse (null si aucune analyse)
	 */
	public Entete entete(Long candidatId, Long cvId, String contenuAnalyse) {
		return (cvId == null ? Optional.<Cv>empty() : cvs.findByIdAndUtilisateurId(cvId, candidatId))
				.map(cv -> entete(cv.getContenu(), cv.getPolice(), cv.getCouleur(), cv.getTaille(), cv.getInterligne()))
				.orElseGet(() -> entete(lire(contenuAnalyse), PoliceCv.SOURCE_SERIF_4, CouleurCv.BLEU, TailleCv.NORMALE,
						InterligneCv.NORMAL));
	}

	private static ContenuCv lire(String contenu) {
		if (contenu == null || contenu.isBlank()) {
			return null;
		}
		try {
			return CONVERTISSEUR.convertToEntityAttribute(contenu);
		} catch (JacksonException | ClassCastException erreur) {
			return null;
		}
	}

	private static Entete entete(ContenuCv contenu, PoliceCv police, CouleurCv couleur, TailleCv taille,
			InterligneCv interligne) {
		ContenuCv.Identite identite = contenu == null ? null : contenu.identite();
		if (identite == null) {
			return new Entete("", List.of(), "", police, couleur, taille, interligne);
		}
		String contact = joindre(Stream.of(identite.ville(), identite.telephone(), identite.email()));
		String liens = joindre(identite.liens() == null ? Stream.empty() : identite.liens().stream().map(ContenuCv.Lien::url));
		List<String> coordonnees = Stream.of(contact, liens).filter(ligne -> !ligne.isEmpty()).toList();
		return new Entete(identite.nomComplet(), coordonnees, sansEspacesAuxBords(identite.ville()), police, couleur,
				taille, interligne);
	}

	private static String joindre(Stream<String> valeurs) {
		return valeurs.filter(Objects::nonNull).map(ContenuCv::sansEspacesAuxBords).filter(v -> !v.isEmpty())
				.collect(Collectors.joining(" · "));
	}

	public record Pdf(String nom, byte[] contenu) {
	}

	/** En-tête de la lettre : nom, lignes de coordonnées, ville (pour la date) et mise en forme du CV. */
	public record Entete(String nom, List<String> coordonnees, String ville, PoliceCv police, CouleurCv couleur,
			TailleCv taille, InterligneCv interligne) {
	}
}
