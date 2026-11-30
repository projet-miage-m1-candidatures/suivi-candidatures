package fr.miage.suivicandidatures.analyses;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import fr.miage.suivicandidatures.analyses.AnalyseCvRepository.LigneResume;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ce que la lettre de motivation reprend d'une analyse : le CV tel qu'il a été analysé, l'offre
 * et les exigences que ce CV prouve. Même règle que le dossier de candidature pour retrouver
 * l'analyse : même offre, sinon même intitulé et même entreprise ; la plus récente gagne.
 */
@Service
public class AnalysePourLettre {

	private final AnalyseCvRepository analyses;
	private final JsonMapper json;

	AnalysePourLettre(AnalyseCvRepository analyses, JsonMapper json) {
		this.analyses = analyses;
		this.json = json;
	}

	public Optional<Source> derniere(Long candidat, Long offreId, String intitule, String entreprise) {
		return analyses.findAllByUtilisateurIdOrderByDateCreationDescIdDesc(candidat).stream()
				.filter(ligne -> correspond(ligne, offreId, intitule, entreprise))
				.findFirst()
				.flatMap(ligne -> analyses.findByIdAndUtilisateurId(ligne.getId(), candidat))
				.map(this::source);
	}

	/** L'analyse dont la lettre est partie, si elle existe encore. */
	public Optional<Source> parId(Long candidat, Long analyseId) {
		return analyseId == null ? Optional.empty()
				: analyses.findByIdAndUtilisateurId(analyseId, candidat).map(this::source);
	}

	static boolean correspond(LigneResume ligne, Long offreId, String intitule, String entreprise) {
		if (offreId != null) {
			return offreId.equals(ligne.getOffreId());
		}
		return normaliser(intitule).equals(normaliser(ligne.getOffreIntitule()))
				&& normaliser(entreprise).equals(normaliser(ligne.getOffreEntreprise()));
	}

	private static String normaliser(String texte) {
		return texte == null ? "" : texte.strip().toLowerCase(Locale.ROOT);
	}

	private Source source(AnalyseCv analyse) {
		RapportAnalyse rapport = analyse.restituer(json);
		List<Exigence> exigences = rapport.exigences() == null ? List.of() : rapport.exigences();
		return new Source(rapport.id(), rapport.cv().id(), rapport.cv().titre(), rapport.cv().langue(), analyse.cvContenu(),
				rapport.offre().texte(), libelles(exigences, Statut.PROUVEE), libelles(exigences, Statut.PARTIELLE));
	}

	private static List<String> libelles(List<Exigence> exigences, Statut statut) {
		return exigences.stream().filter(e -> e.statut() == statut).map(Exigence::libelle).toList();
	}

	/**
	 * @param cvId           CV analysé (il peut avoir été supprimé depuis)
	 * @param cvContenu      CV au format JSON, tel qu'il était au moment de l'analyse
	 * @param prouvees       exigences de l'offre que le CV prouve (expérience, projet, résultat)
	 * @param seulementCitees exigences que le CV cite sans les prouver
	 */
	public record Source(Long analyseId, Long cvId, String cvTitre, String langue, String cvContenu, String offreTexte,
			List<String> prouvees, List<String> seulementCitees) {
	}
}
