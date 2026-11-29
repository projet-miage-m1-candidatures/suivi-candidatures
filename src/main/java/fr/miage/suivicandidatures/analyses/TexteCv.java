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
	private final List<Champ> champs = new ArrayList<>();

	TexteCv(JsonNode contenu) {
		this.contenu = contenu;
		indexer(contenu, "");
	}

	static String normaliser(String texte) {
		return ESPACES.matcher(texte.toLowerCase(Locale.ROOT)
				.replace('’', '\'').replace('‘', '\'')
				.replace('«', '"').replace('»', '"').replace('“', '"').replace('”', '"'))
				.replaceAll(" ").strip().replaceAll(" *\" *", "\"");
	}

	static List<String> mots(String texte) {
		return MOT.matcher(normaliser(texte)).results().map(resultat -> resultat.group()).toList();
	}

	long nombreDeMots() {
		return champs.stream().mapToLong(champ -> MOT.matcher(champ.texte()).results().count()).sum();
	}

	boolean contientMotCle(String termeNormalise) {
		Pattern motEntier = Pattern.compile("(?<!" + CARACTERE_DE_MOT + ")" + Pattern.quote(termeNormalise)
				+ "(?!" + CARACTERE_DE_MOT + ")");
		return champs.stream().anyMatch(champ -> motEntier.matcher(champ.texte()).find());
	}

	String sourceCitation(String citation) {
		String recherche = normaliser(citation);
		if (recherche.isEmpty()) {
			return null;
		}
		return champs.stream().filter(champ -> champ.texte().contains(recherche))
				.map(champ -> section(champ.chemin())).findFirst().orElse(null);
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

	private void indexer(JsonNode noeud, String chemin) {
		if (noeud.isObject()) {
			noeud.properties().forEach(propriete -> indexer(propriete.getValue(),
					chemin.isEmpty() ? propriete.getKey() : chemin + "." + propriete.getKey()));
		} else if (noeud.isArray()) {
			for (int i = 0; i < noeud.size(); i++) {
				indexer(noeud.path(i), chemin + "." + i);
			}
		} else if (noeud.isString()) {
			String texte = normaliser(noeud.stringValue());
			if (!texte.isEmpty()) {
				champs.add(new Champ(chemin, texte));
			}
		}
	}

	private record Champ(String chemin, String texte) {}
}
