package fr.miage.suivicandidatures.analyses;

import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.MANQUANTE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.PROUVEE;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Action;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Lien;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Priorite;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Question;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Reecriture;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

final class VerificationAnalyse {

	// Points forts et manques du rapport : six de chaque.
	private static final int MAX_POINTS = 6;
	private static final int MAX_REECRITURES = 6;
	private static final int MAX_QUESTIONS = 3;
	/** Les chemins que REDACTION autorise : jamais un intitulé de poste, de diplôme ou d'entreprise. */
	private static final Pattern CHEMIN_REECRITURE = Pattern.compile("identite\\.titre|profil|competences\\.\\d+\\.(?:groupe|elements)"
			+ "|savoirEtre\\.\\d+|experiences\\.\\d+\\.(?:description|realisations\\.\\d+)|projets\\.\\d+\\.(?:titre|description)"
			+ "|formations\\.\\d+\\.(?:description|points\\.\\d+\\.texte)|certifications\\.\\d+\\.nom|langues\\.\\d+\\.langue|centresInteret\\.\\d+");

	private VerificationAnalyse() {}

	static List<Action> calculerActions(List<Exigence> exigences, List<GrilleOffre.Exigence> grille) {
		return IntStream.range(0, exigences.size()).filter(i -> exigences.get(i).statut() != PROUVEE)
				.filter(i -> CalculScore.evaluable(exigences.get(i)))
				.mapToObj(i -> {
					Exigence e = exigences.get(i);
					return new Action("a" + (i + 1), "", "", e.id(), priorite(e),
							CalculScore.gain(exigences, grille, e), etape(grille.get(i)), Lien.MODIFIER_CV);
				})
				// Le plus de points d'abord ; à gain égal, la priorité la plus haute.
				.sorted(Comparator.comparingInt(Action::gain).reversed().thenComparing(Action::priorite))
				.toList();
	}

	static List<Action> redigerActions(JsonNode reponse, List<Action> actions, List<Exigence> exigences, String langue) {
		Map<String, JsonNode> conseils = new LinkedHashMap<>();
		for (JsonNode conseil : tableau(reponse.path("conseils"))) {
			conseils.putIfAbsent(texte(conseil, "exigenceId"), conseil);
		}
		Map<String, Exigence> parId = exigences.stream().collect(Collectors.toMap(Exigence::id, e -> e));
		boolean anglais = "EN".equals(langue);
		return actions.stream().map(action -> {
			JsonNode conseil = conseils.getOrDefault(action.exigenceId(), MissingNode.getInstance());
			String titre = texte(conseil, "titre");
			if (titre.isEmpty() || titre.split("[\\s\\p{Z}]+").length > 8) {
				titre = anglais ? "Document this requirement" : "Documenter cette exigence";
			}
			String detail = texte(conseil, "detail");
			if (detail.isEmpty()) {
				String libelle = parId.get(action.exigenceId()).libelle();
				detail = anglais ? "If applicable, document this requirement in the indicated section — " + libelle + "."
						: "Si vous l’avez fait, documentez cette exigence dans la rubrique indiquée — " + libelle + ".";
			}
			return new Action(action.id(), titre, detail, action.exigenceId(), action.priorite(), action.gain(),
					action.etape(), action.lien());
		}).toList();
	}

	static List<Exigence> redigerExigences(JsonNode reponse, List<Exigence> exigences, String langue) {
		JsonNode commentaires = reponse.path("commentaires");
		return IntStream.range(0, exigences.size()).mapToObj(i -> {
			Exigence e = exigences.get(i);
			String commentaire = commentaires.path(i).stringValue("").strip();
			if (commentaire.isEmpty()) {
				commentaire = commentaireParDefaut(e, langue);
			}
			return new Exigence(e.id(), e.libelle(), e.categorie(), e.importance(), e.statut(), e.citation(),
					e.source(), e.motsClesAbsents(), commentaire, e.termesOffre(), e.variantes(), e.citations(),
					e.termesAbsents(), e.duree());
		}).toList();
	}

	static List<String> pointsForts(List<Exigence> exigences) {
		return exigences.stream().filter(e -> e.statut() == PROUVEE).sorted(Comparator.comparing(Exigence::importance))
				.limit(MAX_POINTS).map(Exigence::commentaire).toList();
	}

	static List<String> manques(List<Exigence> exigences) {
		return exigences.stream().filter(e -> e.statut() != PROUVEE)
				.sorted(Comparator.comparing(Exigence::statut, Comparator.reverseOrder()).thenComparing(Exigence::importance))
				.limit(MAX_POINTS).map(Exigence::commentaire).toList();
	}

	static List<Reecriture> verifierReecritures(JsonNode reponse, Instantane cv, TexteCv texte, List<Exigence> exigences) {
		Set<String> admissibles = exigences.stream().filter(e -> e.statut() != PROUVEE).map(Exigence::libelle)
				.collect(Collectors.toSet());
		List<Reecriture> reecritures = new ArrayList<>();
		for (JsonNode brute : tableau(reponse.path("reecritures"))) {
			List<String> libelles = liste(brute.path("exigences")).stream().filter(admissibles::contains).distinct().toList();
			if (libelles.isEmpty()) {
				continue;
			}
			String chemin = brute.path("chemin").stringValue(null);
			if (chemin == null || !CHEMIN_REECRITURE.matcher(chemin).matches()) {
				continue;
			}
			String avant = brute.path("avant").stringValue(null);
			String apres = cv.verifierReecriture(chemin, avant, brute.path("apres").stringValue(null));
			if (apres != null) {
				reecritures.add(new Reecriture(chemin, texte.section(chemin), libelles, avant, apres, texte(brute, "raison")));
				if (reecritures.size() == MAX_REECRITURES) {
					break;
				}
			}
		}
		return List.copyOf(reecritures);
	}

	static List<Question> verifierQuestions(JsonNode reponse, List<Exigence> exigences) {
		Map<String, List<String>> parId = new LinkedHashMap<>();
		for (JsonNode brute : tableau(reponse.path("questions"))) {
			List<String> questions = parId.computeIfAbsent(texte(brute, "exigenceId"), id -> new ArrayList<>());
			for (String question : liste(brute.path("questions"))) {
				if (questions.size() == MAX_QUESTIONS) {
					break;
				}
				if (!questions.contains(question)) {
					questions.add(question);
				}
			}
		}
		return exigences.stream().filter(e -> !parId.getOrDefault(e.id(), List.of()).isEmpty())
				.map(e -> new Question(e.id(), e.libelle(), List.copyOf(parId.get(e.id())))).toList();
	}

	static String texte(JsonNode noeud, String champ) {
		return noeud.path(champ).stringValue("").strip();
	}

	private static List<String> liste(JsonNode noeud) {
		return noeud.isArray() ? noeud.valueStream().map(v -> v.stringValue("").strip())
				.filter(v -> !v.isEmpty()).toList() : List.of();
	}

	static ApiException reponseIllisible() {
		return new ApiException(HttpStatus.BAD_GATEWAY,
				"L'IA n'a pas réussi à analyser ce CV. Réessayez dans un instant.");
	}

	private static Iterable<JsonNode> tableau(JsonNode noeud) {
		return noeud.isArray() ? noeud : List.of();
	}

	private static int etape(GrilleOffre.Exigence exigence) {
		return switch (exigence.categorie()) {
			case COMPETENCE, OUTIL, EXPERIENCE, SAVOIR_ETRE -> 2;
			case FORMATION -> exigence.permis() == null ? 4 : 0;
			case LANGUE -> 6;
			case METHODE, AUTRE -> throw new IllegalArgumentException("Catégorie historique");
		};
	}

	private static Priorite priorite(Exigence exigence) {
		if (exigence.importance() == Importance.OBLIGATOIRE) {
			return exigence.statut() == MANQUANTE ? Priorite.HAUTE : Priorite.MOYENNE;
		}
		return exigence.statut() == MANQUANTE ? Priorite.MOYENNE : Priorite.BASSE;
	}

	private static String commentaireParDefaut(Exigence exigence, String langue) {
		String libelle = exigence.libelle();
		if ("EN".equals(langue)) {
			return switch (exigence.statut()) {
				case PROUVEE -> "The CV provides evidence for " + libelle + ".";
				case PARTIELLE -> "The CV provides partial evidence for " + libelle + ".";
				case MANQUANTE -> "The CV lacks qualifying evidence for " + libelle + ".";
			};
		}
		return switch (exigence.statut()) {
			case PROUVEE -> "Le CV apporte une preuve pour « " + libelle + " ».";
			case PARTIELLE -> "Le CV apporte une preuve partielle pour « " + libelle + " ».";
			case MANQUANTE -> "Le CV ne fournit pas de preuve suffisante pour « " + libelle + " ».";
		};
	}
}
