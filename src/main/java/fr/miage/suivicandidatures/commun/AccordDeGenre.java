package fr.miage.suivicandidatures.commun;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Compare des intitulés sans tenir compte du genre : « Développeuse », « Développeur » et « Développeur·se » donnent le
 * même mot, comme « Chargée » et « Chargé(e) ». Une candidate qui accorde l'intitulé de l'offre le reprend bien.
 */
public final class AccordDeGenre {

	private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
	private static final Pattern MARQUE_INCLUSIVE = Pattern.compile("(?<=\\p{L})(?:\\(\\p{L}{1,4}\\)|·\\p{L}{1,4})");
	/** La même marque détachée du mot : « Comptable confirmé (e) ». */
	private static final Pattern MARQUE_DETACHEE = Pattern.compile(
			"\\s\\((?:e|es|ne|nes|le|les|se|ses|ère|ères|euse|euses|rice|trice)\\)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	/** La mention de genre des offres : « (H/F) », « F/H », « (m/f/d) », « (M/W/D) », « (f/m/x) ». */
	private static final Pattern MENTION_DE_GENRE = Pattern.compile(
			"\\(?(?<![\\p{L}\\p{N}])[HFMWXD](?:\\s*/\\s*[HFMWXD]){1,2}(?![\\p{L}\\p{N}])\\)?", Pattern.CASE_INSENSITIVE);
	private static final Pattern SEPARATEURS = Pattern.compile("[^\\p{L}\\p{N}]+");
	/** Terminaison féminine et sa forme masculine, la plus précise d'abord (« iere » avant « ere »). */
	private static final String[][] TERMINAISONS = {{"euse", "eur"}, {"rice", "eur"}, {"eure", "eur"},
			{"ienne", "ien"}, {"iere", "ier"}, {"ere", "er"}, {"ive", "if"}, {"ante", "ant"}, {"ente", "ent"},
			{"aise", "ais"}, {"aine", "ain"}, {"ale", "al"}, {"ee", "e"}, {"ie", "i"}};

	private AccordDeGenre() {}

	/** Vrai si le texte contient le terme, mot pour mot au genre près. */
	public static boolean contient(String texte, String terme) {
		String cherche = neutre(terme);
		return !cherche.isEmpty() && (" " + neutre(texte) + " ").contains(" " + cherche + " ");
	}

	/**
	 * L'intitulé d'une offre prêt pour un CV ou une lettre : sans mention ni marque de genre. « Chargé(e) de clientèle
	 * (H/F) » donne « Chargé de clientèle », que l'IA accorde ensuite au genre du candidat.
	 */
	public static String sansMentionDeGenre(String intitule) {
		String sans = MENTION_DE_GENRE.matcher(intitule).replaceAll(" ");
		sans = MARQUE_INCLUSIVE.matcher(MARQUE_DETACHEE.matcher(sans).replaceAll("")).replaceAll("");
		return sans.replaceAll("\\s+", " ").trim();
	}

	/** Vrai si le texte garde une mention de genre (« H/F », « (m/f/d) ») ou une marque inclusive (« (e) », « ·e »). */
	public static boolean aUneMentionDeGenre(String texte) {
		return MENTION_DE_GENRE.matcher(texte).find() || MARQUE_DETACHEE.matcher(texte).find()
				|| MARQUE_INCLUSIVE.matcher(texte).find();
	}

	/** Les mots du texte sans accents, en minuscules et au masculin, séparés par une espace. */
	static String neutre(String texte) {
		String uniforme = ACCENTS.matcher(Normalizer.normalize(texte, Normalizer.Form.NFD)).replaceAll("")
				.toLowerCase(Locale.ROOT);
		return SEPARATEURS.splitAsStream(MARQUE_INCLUSIVE.matcher(uniforme).replaceAll(""))
				.filter(mot -> !mot.isEmpty()).map(AccordDeGenre::masculin).collect(Collectors.joining(" "));
	}

	private static String masculin(String mot) {
		for (String[] terminaison : TERMINAISONS) {
			if (mot.endsWith(terminaison[0]) && mot.length() >= terminaison[0].length() + 2) {
				return mot.substring(0, mot.length() - terminaison[0].length()) + terminaison[1];
			}
		}
		return mot;
	}
}
