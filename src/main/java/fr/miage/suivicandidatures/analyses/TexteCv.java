package fr.miage.suivicandidatures.analyses;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

final class TexteCv {

	private static final Pattern ESPACES = Pattern.compile("[\\s\\p{Z}]+");
	private static final String CARACTERE_DE_MOT = "[\\p{L}\\p{M}\\p{N}_]";
	private static final Pattern MOT = Pattern.compile(CARACTERE_DE_MOT + "+(?:['-]" + CARACTERE_DE_MOT + "+)*");

	private final JsonNode contenu;
	private final List<String> champs = new ArrayList<>();

	TexteCv(JsonNode contenu) {
		this.contenu = contenu;
		indexer(contenu);
	}

	static String normaliser(String texte) {
		return uniformiser(texte.toLowerCase(Locale.ROOT));
	}

	static String uniformiser(String texte) {
		return ESPACES.matcher(texte
				.replace('’', '\'').replace('‘', '\'')
				.replace('«', '"').replace('»', '"').replace('“', '"').replace('”', '"'))
				.replaceAll(" ").strip().replaceAll(" *\" *", "\"");
	}

	long nombreDeMots() {
		return champs.stream().mapToLong(champ -> MOT.matcher(normaliser(champ)).results().count()).sum();
	}

	boolean contientMotCle(String terme) {
		RechercheTerme recherche = new RechercheTerme(terme);
		return champs.stream().anyMatch(recherche::trouve);
	}

	String section(String chemin) {
		String[] parties = chemin.split("\\.");
		return switch (parties[0]) {
			case "experiences" -> titreExperience(contenu.path("experiences").path(Integer.parseInt(parties[1])));
			case "projets" -> {
				String titre = contenu.path("projets").path(Integer.parseInt(parties[1])).path("titre").stringValue("");
				yield titre.isBlank() ? "Projets" : titre;
			}
			case "competences", "savoirEtre" -> "Compétences";
			case "formations" -> "Formation";
			case "certifications" -> "Certifications";
			case "langues" -> "Langues";
			case "centresInteret" -> "Centres d’intérêt";
			default -> "Profil";
		};
	}

	static int etape(String chemin) {
		return switch (chemin.split("\\.", 2)[0]) {
			case "competences", "savoirEtre" -> 1;
			case "experiences" -> 2;
			case "projets" -> 3;
			case "formations" -> 4;
			case "certifications" -> 5;
			case "langues", "centresInteret" -> 6;
			default -> 0;
		};
	}

	static String joindre(String premier, String second) {
		if (premier.isBlank()) {
			return second;
		}
		return second.isBlank() ? premier : premier + " · " + second;
	}

	private static String titreExperience(JsonNode experience) {
		String titre = joindre(experience.path("poste").stringValue(""), experience.path("entreprise").stringValue(""));
		return titre.isBlank() ? "Expériences" : titre;
	}

	private void indexer(JsonNode noeud) {
		if (noeud.isObject() || noeud.isArray()) {
			noeud.valueStream().forEach(this::indexer);
		} else if (noeud.isString()) {
			String texte = noeud.stringValue().strip();
			if (!texte.isEmpty()) {
				champs.add(texte);
			}
		}
	}
}
