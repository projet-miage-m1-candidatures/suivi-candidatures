package fr.miage.suivicandidatures.analyses;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Critere;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Niveau;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CalculScoreTests {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void ajouterDockerComposeAugmenteLesNotesEtLaPreuvePrimeSurLaListe() {
		var grille = List.of(outil("Docker Compose", Importance.OBLIGATOIRE), outil("SQL", Importance.OBLIGATOIRE),
				outil("Python", Importance.SOUHAITEE));
		String profil = """
				"identite":{"titre":"Data Engineer","email":"lea@example.test","telephone":"0600000000"},
				"profil":"Migration PostgreSQL"
				""";
		var initial = analyser(grille, "{" + profil + "}", "Data Engineer junior");
		var liste = analyser(grille, "{" + profil + """
				,"competences":[{"groupe":"Data","elements":["Docker Compose","Python"]}]}
				""", "Data Engineer junior");
		var prouve = analyser(grille, "{" + profil + """
				,"competences":[{"groupe":"Data","elements":["Docker Compose","Python"]}],
				"experiences":[{"entreprise":"Sillage","realisations":["Déployé 4 services avec Docker Compose."]}]}
				""", "Data Engineer junior");

		assertThat(List.of(initial, liste, prouve)).extracting(a -> a.exigences().getFirst().statut())
				.containsExactly(Statut.MANQUANTE, Statut.LISTEE, Statut.PROUVEE);
		assertThat(initial.notes()).containsExactly(0, 0, 100, 100, 0, 0);
		assertThat(liste.notes()).containsExactly(13, 60, 100, 100, 0, 25);
		assertThat(prouve.notes()).containsExactly(50, 60, 100, 100, 100, 25);
		assertThat(prouve.exigences().getFirst().citations().getFirst().section()).isEqualTo("Expérience · Sillage");
		assertThat(liste.details().getFirst().lignesCalcul()).contains(
				new RapportAnalyse.LigneCalcul("Seulement listées", "1", "× 0,25", "0,25"));
	}

	@Test
	void uneVarianteProuveLaCompetenceEtUnSeulTermeExactSuffitPourLesMotsCles() {
		var grille = List.of(
				new GrilleOffre.Exigence("SQL", Categorie.OUTIL, Importance.OBLIGATOIRE, List.of("SQL"), List.of("PostgreSQL"),
						null, null, null, List.of(), null),
				new GrilleOffre.Exigence("Tableurs", Categorie.OUTIL, Importance.SOUHAITEE, List.of("Excel", "Calc"), List.of(),
						null, null, null, List.of(), null));
		var analyse = analyser(grille, """
				{"projets":[{"titre":"Suivi de stocks","description":"Relié PostgreSQL à Excel."}]}
				""", "Analyste logistique");
		assertThat(analyse.exigences()).extracting(Exigence::statut).containsExactly(Statut.PROUVEE, Statut.PROUVEE);
		assertThat(analyse.details().get(1).note()).isEqualTo(33);
		assertThat(analyse.details().get(1).details()).containsExactly("SQL", "Calc");
		assertThat(analyse.details().get(1).segments()).containsExactly("PROUVEE", "MANQUANTE");
	}

	@Test
	void arronditChaqueNotePuisSesPointsEtCompteLesProjetsSansLesAnnees() {
		var grille = List.of(outil("Canva", Importance.OBLIGATOIRE), outil("Rédaction", Importance.OBLIGATOIRE),
				outil("Excel", Importance.OBLIGATOIRE));
		var analyse = analyser(grille, """
				{"identite":{"titre":"Chargée de communication","email":"lea@example.test"},
				 "profil":"Rédaction", "projets":[{"titre":"Campagne Canva","description":"Lancée en 2021."},
				 {"description":"Envoyé 12 invitations."}, {"description":"Créé un calendrier."}]}
				""", "Chargé(e) de communication digitale – stage H/F");
		assertThat(analyse.notes()).containsExactly(50, 67, 85, 67, 83, 100);
		assertThat(analyse.details()).extracting(Critere::points).containsExactly(18, 13, 13, 7, 8, 10);
		assertThat(analyse.details().get(4).segments()).containsExactly("PROUVEE", "VIDE", "VIDE");
		assertThat(analyse.details().get(4).objectif()).isEqualTo(40);
		assertThat(CalculScore.total(analyse.details())).isEqualTo(69);
		assertThat(CalculScore.gain(analyse.exigences(), analyse.exigences().getLast())).isEqualTo(11);
		assertThat(CalculScore.niveau(49)).isEqualTo(Niveau.A_RETRAVAILLER);
		assertThat(CalculScore.niveau(50)).isEqualTo(Niveau.A_RENFORCER);
		assertThat(CalculScore.niveau(74)).isEqualTo(Niveau.A_RENFORCER);
		assertThat(CalculScore.niveau(75)).isEqualTo(Niveau.PRET);
	}

	@Test
	void noteLesCriteresVidesEtBorneLesPenalitesEtLesResultats() {
		var vide = analyser(List.of(), "{}", "Logisticien");
		assertThat(vide.notes()).containsExactly(100, 100, 55, 0, 0, 100);
		assertThat(vide.details().get(4).total()).isEqualTo("Aucune réalisation ni projet à évaluer");
		var contenu = json.readTree("""
				{"identite":{"titre":"Logisticien","email":"a@example.test","telephone":"0100000000"},
				 "projets":[{"description":"Traité 25 demandes"}]}
				""");
		var cv = new Instantane(1L, "CV", "FR", contenu, 1, false);
		var ats = LectureAts.lire(cv, new TexteCv(contenu));
		var details = CalculScore.calculer(List.of(), List.of(), ats, "Logisticien", contenu);
		assertThat(CalculScore.total(details)).isEqualTo(100);
		var problemes = java.util.Collections.nCopies(4,
				new RapportAnalyse.Probleme("Blocage", "", RapportAnalyse.Gravite.BLOQUANT, 0));
		var atsBloque = new RapportAnalyse.Ats(ats.format(), ats.pages(), ats.mots(), problemes, ats.regles(), ats.fiche(),
				ats.experiences(), ats.formations(), ats.langues(), ats.competences());
		assertThat(CalculScore.calculer(List.of(), List.of(), atsBloque, "Logisticien", contenu).get(2).note()).isZero();
	}

	private Analyse analyser(List<GrilleOffre.Exigence> grille, String contenu, String intitule) {
		var cv = new Instantane(1L, "CV", "FR", json.readTree(contenu), 1, false);
		var texte = new TexteCv(cv.contenu());
		var evaluation = new EvaluationExigences(cv.contenu(), texte, LocalDate.of(2026, 11, 29));
		var exigences = IntStream.range(0, grille.size()).mapToObj(i -> evaluation.evaluer(i, grille.get(i))).toList();
		return new Analyse(exigences, CalculScore.calculer(exigences, grille, LectureAts.lire(cv, texte), intitule, cv.contenu()));
	}

	private static GrilleOffre.Exigence outil(String terme, Importance importance) {
		return new GrilleOffre.Exigence(terme, Categorie.OUTIL, importance, List.of(terme), List.of(),
				null, null, null, List.of(), null);
	}

	private record Analyse(List<Exigence> exigences, List<Critere> details) {
		List<Integer> notes() {
			return details.stream().map(Critere::note).toList();
		}
	}
}
