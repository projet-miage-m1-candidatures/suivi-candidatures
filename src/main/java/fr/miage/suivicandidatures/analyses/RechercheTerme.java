package fr.miage.suivicandidatures.analyses;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

final class RechercheTerme {

	private static final String BORD = "[\\p{L}\\p{N}]";
	private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
	private static final Pattern NIVEAU_BAC = Pattern.compile("(?i)(?<!" + BORD + ")bac[\\s\\p{Z}]*\\+[\\s\\p{Z}]*(?=\\d)");
	private static final String MARQUE_FEMININ = "(?:\\(e\\)|[·.]e(?:s)?(?!\\p{L}))";
	private static final Pattern FEMININ = Pattern.compile("(?<=\\p{L})" + MARQUE_FEMININ, Pattern.CASE_INSENSITIVE);
	private static final Pattern PLURIEL_OPTIONNEL = Pattern.compile("(?<=\\p{L})\\(s\\)", Pattern.CASE_INSENSITIVE);
	private static final Pattern MOT = Pattern.compile("\\p{L}+");
	private static final Pattern MOT_AVEC_ACCORD = Pattern.compile("\\p{L}[\\p{L}\\p{M}]*"
			+ MARQUE_FEMININ + "?(?:\\(s\\))?", Pattern.CASE_INSENSITIVE);
	private static final Pattern COUPURE = Pattern.compile("\\R+|[•●▪]+|(?<=[.!?])(?=\\h+|$)");
	private static final List<RechercheTerme> APPRENTISSAGE = List.of("apprentissage", "en cours", "je me forme",
			"notions", "découverte", "bases de", "learning", "basic knowledge").stream().map(RechercheTerme::new).toList();

	private final Pattern motif;
	private final boolean sensibleCasse;

	RechercheTerme(String terme) {
		sensibleCasse = terme.codePointCount(0, terme.length()) <= 2;
		String forme = preparer(terme, sensibleCasse, false);
		String accord = preparer(terme, sensibleCasse, true);
		String expression = expression(forme);
		if (!accord.equals(forme)) {
			expression = "(?:" + expression + "|" + expression(accord) + ")";
		}
		motif = Pattern.compile("(?<!" + BORD + ")" + expression + "(?!" + BORD + ")");
	}

	boolean trouve(String texte) {
		return motif.matcher(preparer(texte, sensibleCasse, false)).find()
				|| FEMININ.matcher(texte).find() && motif.matcher(preparer(texte, sensibleCasse, true)).find();
	}

	/** Le texte préparé, sans les passages qui contiennent ce terme. */
	String effacer(String texte) {
		return motif.matcher(preparer(texte, sensibleCasse, false)).replaceAll(" ");
	}

	static String normaliser(String texte) {
		return preparer(texte, false, false);
	}

	static List<String> passages(String texte) {
		return COUPURE.splitAsStream(texte).map(String::strip).filter(s -> !s.isEmpty()).toList();
	}

	static boolean apprentissage(String texte) {
		return APPRENTISSAGE.stream().anyMatch(marqueur -> marqueur.trouve(texte));
	}

	static List<String> mots(String texte) {
		String uniformise = sansAccents(texte).toLowerCase(Locale.ROOT);
		return MOT_AVEC_ACCORD.matcher(uniformise).results().map(resultat -> resultat.group()).toList();
	}

	private String expression(String forme) {
		return sensibleCasse ? Pattern.quote(forme) : Arrays.stream(forme.split(" "))
				.map(RechercheTerme::pluriel).collect(Collectors.joining(" "));
	}

	private static String preparer(String texte, boolean sensibleCasse, boolean avecAccord) {
		String forme = FEMININ.matcher(PLURIEL_OPTIONNEL.matcher(sansAccents(texte)).replaceAll(""))
				.replaceAll(avecAccord ? "e" : "");
		forme = NIVEAU_BAC.matcher(forme).replaceAll("bac+");
		return sensibleCasse ? TexteCv.uniformiser(forme) : TexteCv.normaliser(forme);
	}

	private static String sansAccents(String texte) {
		return ACCENTS.matcher(Normalizer.normalize(texte, Normalizer.Form.NFD)).replaceAll("");
	}

	private static String pluriel(String mot) {
		if (!MOT.matcher(mot).matches() || mot.length() < 3) {
			return Pattern.quote(mot);
		}
		if (mot.endsWith("s") || mot.endsWith("x")) {
			return Pattern.quote(mot.substring(0, mot.length() - 1)) + "(?:" + mot.charAt(mot.length() - 1) + ")?";
		}
		return Pattern.quote(mot) + "[sx]?";
	}
}
