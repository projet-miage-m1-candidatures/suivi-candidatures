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
				.containsExactly(Statut.MANQUANTE, Statut.PARTIELLE, Statut.PROUVEE);
		assertThat(initial.notes()).containsExactly(0, 0, 100, 100, 0, 0);
		assertThat(liste.notes()).containsExactly(25, 60, 100, 100, 0, 50);
		assertThat(prouve.notes()).containsExactly(50, 60, 100, 100, 100, 50);
		assertThat(prouve.exigences().getFirst().citations().getFirst().section()).isEqualTo("Expérience · Sillage");
		assertThat(liste.details().getFirst().lignesCalcul()).contains(
				new RapportAnalyse.LigneCalcul("Partielles", "1", "× 0,5", "0,5"));
	}

	@Test
	void deuxPreuvesEtDeuxPartiellesSurCinqDonnentSoixantePourCent() {
		var grille = List.of("SQL", "Airflow", "Docker", "Git", "SCRUM").stream()
				.map(terme -> outil(terme, Importance.OBLIGATOIRE)).toList();
		var analyse = analyser(grille, """
				{"experiences":[{"realisations":["Migration SQL."]}],
				 "projets":[{"description":"Orchestré avec Airflow."}],
				 "competences":[{"elements":["Docker","Git"]}]}
				""", "Data Engineer");

		var cles = analyse.details().getFirst();
		assertThat(cles.poids()).isEqualTo(50);
		assertThat(cles.note()).isEqualTo(60);
		assertThat(cles.points()).isEqualTo(30);
		assertThat(cles.total()).isEqualTo("3 sur 5 exigences");
		assertThat(cles.segments()).containsExactly("PROUVEE", "PROUVEE", "PARTIELLE", "PARTIELLE", "MANQUANTE");
		assertThat(cles.legende()).containsExactly(
				new RapportAnalyse.Ligne("PROUVEE", 2, "Prouvées"),
				new RapportAnalyse.Ligne("PARTIELLE", 2, "Partielles"),
				new RapportAnalyse.Ligne("MANQUANTE", 1, "Manquantes"));
		assertThat(cles.lignesCalcul()).containsExactly(
				new RapportAnalyse.LigneCalcul("Prouvées", "2", "× 1", "2"),
				new RapportAnalyse.LigneCalcul("Partielles", "2", "× 0,5", "1"),
				new RapportAnalyse.LigneCalcul("Manquantes", "1", "× 0", "0"));
		assertThat(CalculScore.gain(analyse.exigences(), grille, analyse.exigences().getLast())).isEqualTo(12);
		assertThat(CalculScore.gain(analyse.exigences(), grille, analyse.exigences().get(2))).isEqualTo(5);
		var atouts = analyse.details().getLast();
		assertThat(atouts.poids()).isZero();
		assertThat(atouts.note()).isZero();
		assertThat(atouts.points()).isZero();
		assertThat(atouts.total()).isEqualTo("Aucune compétence souhaitée dans l'offre");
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
		assertThat(analyse.notes()).containsExactly(50, 67, 85, 67, 83, 0);
		assertThat(analyse.details()).extracting(Critere::points).containsExactly(25, 7, 14, 7, 9, 0);
		assertThat(analyse.details().get(4).segments()).containsExactly("PROUVEE", "VIDE", "VIDE");
		assertThat(analyse.details().get(4).objectif()).isEqualTo(40);
		assertThat(CalculScore.total(analyse.details())).isEqualTo(62);
		assertThat(CalculScore.gain(analyse.exigences(), grille, analyse.exigences().getLast())).isEqualTo(21);
		assertThat(CalculScore.niveau(49)).isEqualTo(Niveau.A_RETRAVAILLER);
		assertThat(CalculScore.niveau(50)).isEqualTo(Niveau.A_RENFORCER);
		assertThat(CalculScore.niveau(74)).isEqualTo(Niveau.A_RENFORCER);
		assertThat(CalculScore.niveau(75)).isEqualTo(Niveau.PRET);
	}

	@Test
	void reconnaitLIntituleAccordeAuGenreDuTitre() {
		var accorde = analyser(List.of(), """
				{"identite":{"titre":"Développeuse Web & E-commerce"}}
				""", "Développeur Web & E-commerce (H/F)");
		assertThat(accorde.notes().get(3)).isEqualTo(100);
		var partiel = analyser(List.of(), """
				{"identite":{"titre":"Assistante de direction"}}
				""", "Assistant(e) commercial(e) H/F");
		assertThat(partiel.notes().get(3)).isEqualTo(50);
	}

	@Test
	void noteLesCriteresVidesEtBorneLesPenalitesEtLesResultats() {
		var vide = analyser(List.of(), "{}", "Logisticien");
		assertThat(vide.notes()).containsExactly(0, 0, 55, 0, 0, 0);
		assertThat(vide.details()).extracting(Critere::poids).containsExactly(0, 0, 43, 29, 28, 0);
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

	@Test
	void repartitLePoidsDesCriteresSansRienAEvaluerSurLesAutres() {
		assertThat(CalculScore.repartir(List.of(true, true, true, true, true, true))).containsExactly(45, 10, 15, 10, 10, 10);
		assertThat(CalculScore.repartir(List.of(true, true, true, true, true, false))).containsExactly(50, 11, 17, 11, 11, 0);
		assertThat(CalculScore.repartir(List.of(false, false, true, true, true, false))).containsExactly(0, 0, 43, 29, 28, 0);
		assertThat(CalculScore.repartir(List.of(false, false, false, false, false, false))).containsOnly(0);
	}

	@Test
	void unResultatChiffreEstUnVolumeUneEvolutionOuUnMontantPasUneAnneeNiUnNiveau() {
		assertThat(List.of("Envoyé 12 invitations.", "Gagné +25 abonnés", "Réduit les coûts de −40 %",
				"Servi 3 000 utilisateurs", "Accéléré ×3 le chargement", "Budget de 15 k€", "Taux de 98,5 %"))
				.allMatch(CalculScore::chiffree);
		assertThat(List.of("Lancée en 2021.", "Étudiant en M1 MIAGE", "Scripts en Python 3", "Niveau bac+5",
				"2 ans d'expérience", "Version 2 et 3 du site", "Créé un calendrier."))
				.noneMatch(CalculScore::chiffree);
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
