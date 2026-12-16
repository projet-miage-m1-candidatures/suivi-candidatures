package fr.miage.suivicandidatures.cv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class MiseEnFormeCvTests {

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			2026-04 | 2026-04 | avr. 2026
			2026    | 2026    | 2026
			2026-04 | 2026-05 | avr. 2026 – mai 2026
			2025    | 2026    | 2025 – 2026
			""")
	void fusionneDeuxDatesIdentiques(String debut, String fin, String attendu) {
		assertThat(DatesCv.periode(debut, fin, false, false, false)).isEqualTo(attendu);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', nullValues = "NULL", textBlock = """
			0782967747          | 07 82 96 77 47
			' 07.82.96.77.47 '  | 07 82 96 77 47
			07-82-96-77-47      | 07 82 96 77 47
			+33782967747        | +33 7 82 96 77 47
			+380 44 123 4567    | +380 44 123 4567
			0012                | 0012
			NULL                | ''
			""")
	void groupeUnNumeroFrancaisParDeuxChiffres(String numero, String attendu) {
		assertThat(CvHtml.telephone(numero)).isEqualTo(attendu);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			https://www.linkedin.com/in/nebylytsia-kyrylo/ | linkedin.com/in/nebylytsia-kyrylo
			https://github.com/NebylytsiaKyrylo            | github.com/NebylytsiaKyrylo
			HTTP://WWW.Exemple.fr                          | Exemple.fr
			https://exemple.fr/www.page/                   | exemple.fr/www.page
			""")
	void afficheUnLienSansLibelleEnAdresseCourte(String url, String attendu) {
		assertThat(CvHtml.adresseCourte(url)).isEqualTo(attendu);
	}

	@Test
	void neCoupeJamaisUneLigneJusteApresUneApostrophe() {
		assertThat(morceaux("projets d’infrastructure d’information")).containsExactly("projets ", "d’infrastructure ", "d’information");
	}

	// Ce que ferait une espace insécable, sans changer le texte que lit un ATS.
	@ParameterizedTest
	@MethodSource("coupuresTypographiques")
	void neCoupePasLaOuLaTypographieFrancaiseVeutUneEspaceInsecable(String texte, List<String> attendus) {
		assertThat(morceaux(texte)).containsExactlyElementsOf(attendus);
	}

	private static Stream<Arguments> coupuresTypographiques() {
		return Stream.of(
				Arguments.of("Spécialisation : conception", List.of("Spécialisation : ", "conception")),
				Arguments.of("Quoi ? Oui ; non !", List.of("Quoi ? ", "Oui ; ", "non !")),
				Arguments.of("SARL « Vira », Tcherkassy", List.of("SARL ", "« Vira », ", "Tcherkassy")),
				Arguments.of("plus de 15 000 exemplaires", List.of("plus ", "de ", "15 000 ", "exemplaires")),
				Arguments.of("1 000 000 vues", List.of("1 000 000 ", "vues")),
				Arguments.of("USUST (ex. NMETAU), Dnipro", List.of("USUST ", "(ex. NMETAU), ", "Dnipro")),
				Arguments.of("Marathon 2025 100 km", List.of("Marathon ", "2025 ", "100 ", "km")),
				Arguments.of("07 82 96 77 47", List.of("07 ", "82 ", "96 ", "77 ", "47")));
	}

	private static List<String> morceaux(String texte) {
		CoupuresDeLigne coupures = new CoupuresDeLigne();
		coupures.setText(texte);
		List<String> morceaux = new ArrayList<>();
		int debut = 0;
		for (int fin = coupures.next(); fin > 0; fin = coupures.next()) {
			morceaux.add(texte.substring(debut, fin));
			debut = fin;
		}
		return morceaux;
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', nullValues = "NULL", value = {
			"92800  | Puteaux | 92800 Puteaux",
			"NULL   | Puteaux | Puteaux",
			"' '    | Puteaux | Puteaux",
			"92800  | ''      | 92800"})
	void placeLeCodePostalAvantLaVille(String codePostal, String ville, String attendu) {
		ContenuCv.Identite identite = new ContenuCv.Identite("Alex", "Moreau", "", ville, codePostal, "", "", null,
				List.of(), List.of());
		assertThat(identite.localite()).isEqualTo(attendu);
	}
}
