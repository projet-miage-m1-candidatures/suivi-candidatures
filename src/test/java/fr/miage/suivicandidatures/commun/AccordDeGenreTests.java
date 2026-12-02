package fr.miage.suivicandidatures.commun;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** L'intitulé d'une offre repris dans un CV ou une lettre, sans « H/F », « (m/f/d) » ni « (e) ». */
class AccordDeGenreTests {

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			Supply Chain Analyst (m/f/d)                                        | Supply Chain Analyst
			Chargé·e de marketing digital                                       | Chargé de marketing digital
			Comptable confirmé(e)                                               | Comptable confirmé
			Comptable confirmé (e)                                              | Comptable confirmé
			CONSEILLER (ÈRE) CLIENTÈLE                                          | CONSEILLER CLIENTÈLE
			Chargé(e) de communication digitale en alternance (H/F)             | Chargé de communication digitale en alternance
			Chargé de recrutement (F/H)                                         | Chargé de recrutement
			Comptable général H/F                                               | Comptable général
			UX/UI Designer (M/W/D)                                              | UX/UI Designer
			Développeur C/C++ H/F                                               | Développeur C/C++
			""")
	void retireLaMentionEtLaMarqueDeGenre(String offre, String attendu) {
		assertThat(AccordDeGenre.sansMentionDeGenre(offre)).isEqualTo(attendu);
	}

	@ParameterizedTest
	@ValueSource(strings = {"Supply Chain Analyst (m/f/d)", "Comptable confirmé (e)", "Chargé(e) de clientèle",
			"Chargé·e de marketing", "Développeur web H/F"})
	void repereUneMentionDeGenreRestee(String titre) {
		assertThat(AccordDeGenre.aUneMentionDeGenre(titre)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"Développeuse Web & E-commerce junior", "UX/UI Designer", "Data Analyst (Power BI)",
			"Chargée de marketing digital — Bachelor"})
	void laisseUnTitreAccorde(String titre) {
		assertThat(AccordDeGenre.aUneMentionDeGenre(titre)).isFalse();
	}

	@ParameterizedTest
	@CsvSource({"Développeuse web junior, Développeur web", "Chargée de clientèle, Chargé(e) de clientèle",
			"Directrice commerciale, Directeur commercial"})
	void reconnaitLeMemeIntituleAuGenrePres(String texte, String terme) {
		assertThat(AccordDeGenre.contient(texte, terme)).isTrue();
	}
}
