package fr.miage.suivicandidatures.analyses;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Action;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Lien;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.MotCle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Priorite;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Question;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Reecriture;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

final class VerificationAnalyse {

	private static final int MAX_EXIGENCES = 20;
	private static final int MAX_ACTIONS = 6;
	private static final int MAX_REECRITURES = 6;
	private static final int MAX_QUESTIONS = 3;

	private VerificationAnalyse() {}

	static Exigences verifierExigences(JsonNode reponse, TexteCv texte, String langue) {
		JsonNode brutes = reponse.path("exigences");
		if (!brutes.isArray() || brutes.isEmpty()) {
			throw reponseIllisible();
		}
		Map<String, MotCle> motsCles = new LinkedHashMap<>();
		List<Exigence> exigences = new ArrayList<>();
		for (int i = 0; i < Math.min(brutes.size(), MAX_EXIGENCES); i++) {
			JsonNode brute = brutes.path(i);
			String libelle = texte(brute, "libelle");
			Categorie categorie = valeur(Categorie.class, brute, "categorie");
			Importance importance = valeur(Importance.class, brute, "importance");
			Statut statut = valeur(Statut.class, brute, "statut");
			if (libelle.isEmpty() || categorie == null || importance == null || statut == null) {
				throw reponseIllisible();
			}

			String citation = brute.path("citation").stringValue("");
			String source = statut == Statut.MANQUANTE ? null : texte.sourceCitation(citation);
			boolean preuveRefusee = source == null && statut == Statut.PROUVEE;
			if (preuveRefusee) {
				statut = Statut.PARTIELLE;
			}
			String commentaire = texte(brute, "commentaire");
			if (preuveRefusee || TexteCv.normaliser(commentaire).isEmpty()) {
				commentaire = commentaireParDefaut(statut, source, langue);
			}
			List<String> absents = liste(brute.path("motsCles")).stream().map(terme ->
					motsCles.computeIfAbsent(TexteCv.normaliser(terme),
							cle -> new MotCle(terme, texte.contientMotCle(cle))))
					.distinct().filter(mot -> !mot.present()).map(MotCle::terme).toList();
			exigences.add(new Exigence("e" + (i + 1), libelle, categorie, importance, statut,
					source == null ? null : citation, source, absents, commentaire));
		}
		return new Exigences(List.copyOf(exigences), List.copyOf(motsCles.values()));
	}

	static List<Reecriture> verifierReecritures(JsonNode reponse, Instantane cv, TexteCv texte) {
		List<Reecriture> reecritures = new ArrayList<>();
		for (JsonNode brute : tableau(reponse.path("reecritures"))) {
			String chemin = brute.path("chemin").stringValue(null);
			String avant = brute.path("avant").stringValue(null);
			String apres = cv.verifierReecriture(chemin, avant, brute.path("apres").stringValue(null));
			if (apres != null) {
				reecritures.add(new Reecriture(chemin, texte.section(chemin), liste(brute.path("exigences")),
						avant, apres, texte(brute, "raison")));
				if (reecritures.size() == MAX_REECRITURES) {
					break;
				}
			}
		}
		return List.copyOf(reecritures);
	}

	static List<Action> verifierActions(JsonNode reponse, List<Exigence> exigences, List<Reecriture> reecritures) {
		Map<String, Exigence> parId = exigences.stream().collect(Collectors.toMap(Exigence::id, e -> e));
		List<Action> actions = new ArrayList<>();
		for (JsonNode brute : tableau(reponse.path("actions"))) {
			Exigence exigence = parId.get(texte(brute, "exigenceId"));
			Lien lien = valeur(Lien.class, brute, "lien");
			String titre = texte(brute, "titre");
			if (exigence == null || lien == null || titre.isEmpty()) {
				continue;
			}
			int etape = etape(lien, exigence, reecritures);
			if (etape >= 0) {
				actions.add(new Action("a" + (actions.size() + 1), titre, texte(brute, "detail"), exigence.id(),
						priorite(exigence), CalculScore.gain(exigences, exigence), etape, lien));
			}
			if (actions.size() == MAX_ACTIONS) {
				break;
			}
		}
		return actions.stream().sorted(Comparator.comparingInt(Action::gain).reversed()).toList();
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

	static List<String> liste(JsonNode noeud) {
		return noeud.isArray() ? noeud.valueStream().map(v -> v.stringValue("").strip())
				.filter(v -> !TexteCv.normaliser(v).isEmpty()).toList() : List.of();
	}

	static ApiException reponseIllisible() {
		return new ApiException(HttpStatus.BAD_GATEWAY,
				"L'IA n'a pas réussi à analyser ce CV. Réessayez dans un instant.");
	}

	private static Iterable<JsonNode> tableau(JsonNode noeud) {
		return noeud.isArray() ? noeud : List.of();
	}

	private static <T extends Enum<T>> T valeur(Class<T> type, JsonNode noeud, String champ) {
		try {
			return Enum.valueOf(type, texte(noeud, champ));
		} catch (IllegalArgumentException invalide) {
			return null;
		}
	}

	private static int etape(Lien lien, Exigence exigence, List<Reecriture> reecritures) {
		return switch (lien) {
			case AJOUTER_PROJET -> 3;
			case REECRITURE -> reecritures.stream().filter(r -> r.exigences().contains(exigence.libelle()))
					.mapToInt(r -> TexteCv.etape(r.chemin())).findFirst().orElse(-1);
			case MODIFIER_CV -> switch (exigence.categorie()) {
				case COMPETENCE, OUTIL -> 1;
				case EXPERIENCE, METHODE -> 2;
				case FORMATION -> 4;
				case LANGUE -> 6;
				case AUTRE -> 0;
			};
		};
	}

	private static Priorite priorite(Exigence exigence) {
		if (exigence.importance() == Importance.OBLIGATOIRE && exigence.statut() == Statut.MANQUANTE) {
			return Priorite.HAUTE;
		}
		if (exigence.importance() == Importance.OBLIGATOIRE && exigence.statut() == Statut.PARTIELLE
				|| exigence.importance() == Importance.SOUHAITEE && exigence.statut() == Statut.MANQUANTE) {
			return Priorite.MOYENNE;
		}
		return Priorite.BASSE;
	}

	private static String commentaireParDefaut(Statut statut, String source, String langue) {
		if ("EN".equals(langue)) {
			return switch (statut) {
				case PROUVEE -> "Evidence found in the CV.";
				case PARTIELLE -> source == null ? "No supporting quote was found." : "The CV gives partial evidence.";
				case MANQUANTE -> "The analysis found no evidence for this requirement.";
			};
		}
		return switch (statut) {
			case PROUVEE -> "Le CV contient une preuve pour cette exigence.";
			case PARTIELLE -> source == null ? "Aucune citation vérifiable n'a été trouvée." : "Le CV apporte une preuve partielle.";
			case MANQUANTE -> "L'analyse n'a relevé aucune preuve pour cette exigence.";
		};
	}

	record Exigences(List<Exigence> exigences, List<MotCle> motsCles) {}
}
