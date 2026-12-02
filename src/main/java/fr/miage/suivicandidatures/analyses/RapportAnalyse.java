package fr.miage.suivicandidatures.analyses;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonAlias;

record RapportAnalyse(Long id, Instant dateCreation, Cv cv, Offre offre, int score, Niveau niveau,
		String resume, List<String> pointsForts, List<String> manques, List<Exigence> exigences,
		List<MotCle> motsCles, List<Action> actions, List<Reecriture> reecritures, List<Question> questions,
		Ats ats, List<Critere> detailScore, LocalDate dateCalcul) {

	enum Niveau { PRET, A_RENFORCER, A_RETRAVAILLER }
	enum Categorie { COMPETENCE, OUTIL, EXPERIENCE, FORMATION, LANGUE, SAVOIR_ETRE, METHODE, AUTRE }
	enum Importance { OBLIGATOIRE, SOUHAITEE }
	enum Statut {
		PROUVEE,
		@JsonAlias("LISTEE") PARTIELLE,
		MANQUANTE
	}
	enum Priorite { HAUTE, MOYENNE, BASSE }
	enum Lien { MODIFIER_CV, AJOUTER_PROJET, REECRITURE }
	enum Gravite { BLOQUANT, GENANT }

	// cvId et offreId (null si le CV ou l'offre a été supprimé) : le dossier d'une candidature retrouve ainsi ses analyses.
	record Resume(Long id, Instant dateCreation, int score, Niveau niveau, Long cvId, String cvTitre,
			Long offreId, String intitule, String entreprise) {}

	record Cv(Long id, String titre, String langue) {}

	record Offre(Long offreId, String intitule, String entreprise, String lieu, String url, String texte) {}

	/** {@code duree} : l'offre demande une durée (« 2 ans d'expérience ») ; null pour une analyse antérieure à ce champ. */
	record Exigence(String id, String libelle, Categorie categorie, Importance importance, Statut statut,
			String citation, String source, List<String> motsClesAbsents, String commentaire,
			List<String> termesOffre, List<String> variantes, List<Citation> citations, List<String> termesAbsents,
			Boolean duree) {}

	record Citation(String section, String texte) {}

	record MotCle(String terme, boolean present) {}

	record Action(String id, String titre, String detail, String exigenceId, Priorite priorite,
			int gain, int etape, Lien lien) {}

	record Reecriture(String chemin, String section, List<String> exigences, String avant, String apres,
			String raison) {}

	record Question(String exigenceId, String exigence, List<String> questions) {}

	record Ats(String format, int pages, long mots, List<Probleme> problemes, List<Regle> regles, Fiche fiche,
			List<Experience> experiences, List<Formation> formations, List<String> langues, List<String> competences) {}

	record Probleme(String titre, String detail, Gravite gravite, int etape) {}

	record Regle(String libelle, boolean respectee, String detail) {
		Regle(String libelle, String detail) {
			this(libelle, detail == null, detail);
		}
	}

	record Fiche(String nom, String titre, String ville, String email, String telephone, List<String> liens) {}

	record Experience(String poste, String entreprise, String lieu, String periode, List<String> realisations) {}

	record Formation(String diplome, String etablissement, String periode) {}

	record Critere(String code, String libelle, int poids, int note, int points, List<String> calcul,
			List<String> segments, List<Ligne> legende, List<LigneCalcul> lignesCalcul, String total,
			List<String> details, Integer objectif) {}

	record Ligne(String statut, int nombre, String libelle) {}

	record LigneCalcul(String libelle, String nombre, String coefficient, String valeur) {}

	record Resultat(String resume, List<String> pointsForts, List<String> manques, List<Exigence> exigences,
			List<MotCle> motsCles, List<Action> actions, List<Reecriture> reecritures, List<Question> questions,
			Ats ats, List<Critere> detailScore, LocalDate dateCalcul) {}
}
