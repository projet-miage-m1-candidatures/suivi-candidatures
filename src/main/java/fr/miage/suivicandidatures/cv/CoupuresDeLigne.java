package fr.miage.suivicandidatures.cv;

import java.text.BreakIterator;
import java.util.Locale;
import java.util.Set;

import com.openhtmltopdf.extend.FSTextBreaker;
import com.openhtmltopdf.layout.UrlAwareLineBreakIterator;

/**
 * Coupures de ligne du PDF : celles d'openhtmltopdf, sauf là où la typographie française veut une espace insécable.
 * Le découpage de Java coupe à ces endroits :
 * <ul>
 * <li>juste après une apostrophe typographique : « d’ | information » (mais pas « d' | information ») ;</li>
 * <li>avant « : ; ! ? » » et après « « » : « conception | : », « « | Vira » » ;</li>
 * <li>entre les groupes de chiffres d'un nombre : « 15 | 000 » ;</li>
 * <li>après une abréviation : « (ex. | NMETAU) ».</li>
 * </ul>
 * Le navigateur suit déjà les deux premières règles (règles Unicode), pas les deux dernières : l'aperçu peut y couper.
 * Le texte garde ses espaces ordinaires : un ATS lit ce qui a été saisi, sans espaces insécables à interpréter.
 */
final class CoupuresDeLigne implements FSTextBreaker {

	private static final String JAMAIS_EN_DEBUT_DE_LIGNE = ":;!?»";
	private static final Set<String> ABREVIATIONS = Set.of("ex.", "cf.", "env.");

	private final FSTextBreaker coupures = new UrlAwareLineBreakIterator(BreakIterator.getLineInstance(Locale.FRENCH));
	private String texte = "";

	@Override
	public void setText(String texte) {
		this.texte = texte;
		coupures.setText(texte);
	}

	@Override
	public int next() {
		int position = coupures.next();
		while (position > 0 && position < texte.length() && interdite(position)) {
			position = coupures.next();
		}
		return position;
	}

	/** La coupure placerait texte[position] en début de ligne. */
	private boolean interdite(int position) {
		char suivant = texte.charAt(position);
		if ((texte.charAt(position - 1) == '’' && Character.isLetter(suivant))
				|| JAMAIS_EN_DEBUT_DE_LIGNE.indexOf(suivant) >= 0) {
			return true;
		}
		String precedent = motAvant(position);
		return precedent.equals("«") || ABREVIATIONS.contains(precedent.toLowerCase(Locale.ROOT))
				|| milliers(precedent, position);
	}

	/** Le mot qui finit la ligne, sans ses espaces ni la parenthèse qui l'ouvre : « (ex. » donne « ex. ». */
	private String motAvant(int position) {
		int fin = position;
		while (fin > 0 && Character.isWhitespace(texte.charAt(fin - 1))) {
			fin--;
		}
		int debut = fin;
		while (debut > 0 && !Character.isWhitespace(texte.charAt(debut - 1)) && texte.charAt(debut - 1) != '(') {
			debut--;
		}
		return texte.substring(debut, fin);
	}

	/** « 15 000 » : un à trois chiffres, puis un groupe d'exactement trois. */
	private boolean milliers(String precedent, int position) {
		int fin = position + 3;
		return !precedent.isEmpty() && precedent.length() <= 3 && chiffres(precedent)
				&& fin <= texte.length() && chiffres(texte.substring(position, fin))
				&& (fin == texte.length() || !Character.isDigit(texte.charAt(fin)));
	}

	private static boolean chiffres(String morceau) {
		return morceau.chars().allMatch(Character::isDigit);
	}
}
