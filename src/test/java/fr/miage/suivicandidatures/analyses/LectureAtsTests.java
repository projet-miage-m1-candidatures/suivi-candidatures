package fr.miage.suivicandidatures.analyses;

import static org.assertj.core.api.Assertions.assertThat;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Gravite;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Probleme;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Regle;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class LectureAtsTests {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void rendLaFicheEtLesSixRegles() {
		var contenu = json.readTree("""
				{"identite":{"prenom":"Alex","nom":"Moreau","titre":"Data engineer","ville":"Paris",
				 "email":"alex@example.test","telephone":"0600000000","liens":[{"url":"https://example.test"}]},
				 "experiences":[{"poste":"Stagiaire","entreprise":"Nordlys","lieu":"Paris","debut":"2024","fin":"2026",
				 "realisations":["Livré deux pipelines"]}],
				 "formations":[{"diplome":"MIAGE","etablissement":"Nanterre","debut":"2025-09"}],
				 "langues":[{"langue":"Anglais","niveau":"B2"}],
				 "competences":[{"groupe":"Langages","elements":["SQL","Python"]}],"savoirEtre":["Rigueur"]}
				""");
		var ats = LectureAts.lire(new Instantane(1L, "CV", "FR", contenu, 2, false), new TexteCv(contenu));

		assertThat(ats.pages()).isEqualTo(2);
		assertThat(ats.format()).isEqualTo("PDF texte");
		assertThat(ats.mots()).isPositive();
		assertThat(ats.regles()).hasSize(6).allMatch(Regle::respectee);
		assertThat(ats.regles()).allMatch(regle -> regle.detail() == null);
		assertThat(ats.problemes()).isEmpty();
		assertThat(ats.fiche().nom()).isEqualTo("Alex Moreau");
		assertThat(ats.fiche().liens()).containsExactly("https://example.test");
		assertThat(ats.experiences().getFirst().periode()).isEqualTo("2024 – 2026");
		assertThat(ats.formations().getFirst().periode()).isEqualTo("2025-09");
		assertThat(ats.langues()).containsExactly("Anglais · B2");
		assertThat(ats.competences()).containsExactly("SQL", "Python", "Rigueur");
	}

	@Test
	void indiqueLesProblemesEtLesEtapes() {
		var contenu = json.readTree("""
				{"identite":{"nom":"Moreau","email":" ","telephone":null},
				 "experiences":[{"debut":"02/2024"}]}
				""");
		var ats = LectureAts.lire(new Instantane(1L, "CV", "FR", contenu, 1, true), new TexteCv(contenu));

		assertThat(ats.regles()).filteredOn(regle -> !regle.respectee()).extracting(Regle::detail)
				.containsExactly("Le modèle Élégant utilise deux colonnes.",
						"Une date des expériences n'est pas au format AAAA ou AAAA-MM.",
						"L'e-mail et le téléphone manquent.");
		assertThat(ats.problemes()).extracting(Probleme::etape).containsExactly(0, 2, 0, 0);
		assertThat(ats.problemes()).extracting(Probleme::gravite)
				.containsExactly(Gravite.GENANT, Gravite.GENANT, Gravite.BLOQUANT, Gravite.GENANT);
		assertThat(ats.mots()).isEqualTo(3);
	}

	@Test
	void accepteLaDateDeDisponibiliteComplete() {
		var contenu = json.readTree("""
				{"identite":{"email":"alex@example.test"},
				 "disponibilite":{"immediate":false,"date":"2027-01-15"}}
				""");
		var ats = LectureAts.lire(new Instantane(1L, "CV", "FR", contenu, 1, false), new TexteCv(contenu));

		assertThat(ats.regles()).contains(new Regle("Dates au même format", true, null));
		assertThat(ats.regles()).filteredOn(regle -> !regle.respectee()).extracting(Regle::detail)
				.containsExactly("Le téléphone manque.");
		assertThat(ats.problemes()).extracting(Probleme::titre).containsExactly("Numéro de téléphone introuvable");
	}
}
