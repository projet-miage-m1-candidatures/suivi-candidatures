package fr.miage.suivicandidatures.analyses;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Ats;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Experience;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Fiche;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Formation;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Gravite;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Probleme;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Regle;
import fr.miage.suivicandidatures.cv.CvPourAnalyse;
import fr.miage.suivicandidatures.cv.CvPourAnalyse.Instantane;
import tools.jackson.databind.JsonNode;

final class LectureAts {

	private LectureAts() {}

	static Ats lire(Instantane cv, TexteCv texte) {
		JsonNode contenu = cv.contenu();
		JsonNode identite = contenu.path("identite");
		String email = texte(identite, "email");
		String telephone = texte(identite, "telephone");
		String sectionDates = sectionDateInvalide(contenu);

		List<Regle> regles = List.of(
				new Regle("Une seule colonne, sans tableau",
						cv.deuxColonnes() ? "Le modèle Élégant utilise deux colonnes." : null),
				new Regle("Titres de sections standard", null),
				new Regle("Du vrai texte, pas une image", null),
				new Regle("Ni icônes ni photo à la place du texte", null),
				new Regle("Dates au même format", detailDates(sectionDates)),
				new Regle("Coordonnées complètes", detailCoordonnees(email, telephone)));

		List<Probleme> problemes = new ArrayList<>();
		if (cv.deuxColonnes()) {
			problemes.add(new Probleme("Modèle à deux colonnes", "Les colonnes peuvent perturber l'ordre de lecture.",
					Gravite.GENANT, 0));
		}
		if (sectionDates != null) {
			problemes.add(new Probleme("Dates au format irrégulier", "Les dates au format AAAA ou AAAA-MM sont plus faciles à lire.",
					Gravite.GENANT, TexteCv.etape(sectionDates)));
		}
		if (email.isEmpty()) {
			problemes.add(new Probleme("Adresse e-mail introuvable", "Ajoutez une adresse pour être contacté.",
					Gravite.BLOQUANT, 0));
		}
		if (telephone.isEmpty()) {
			problemes.add(new Probleme("Numéro de téléphone introuvable", "Ajoutez un numéro pour être contacté.",
					Gravite.GENANT, 0));
		}

		Fiche fiche = new Fiche((texte(identite, "prenom") + " " + texte(identite, "nom")).strip(),
				nonVide(texte(identite, "titre")), nonVide(texte(identite, "ville")), nonVide(email), nonVide(telephone),
				identite.path("liens").valueStream().map(lien -> texte(lien, "url")).filter(url -> !url.isEmpty()).toList());
		List<Experience> experiences = contenu.path("experiences").valueStream()
				.map(e -> new Experience(texte(e, "poste"), texte(e, "entreprise"), texte(e, "lieu"),
						periode(e, true, cv.langue()), valeurs(e.path("realisations")))).toList();
		List<Formation> formations = contenu.path("formations").valueStream()
				.map(f -> new Formation(texte(f, "diplome"), texte(f, "etablissement"), periode(f, false, cv.langue())))
				.toList();
		List<String> langues = contenu.path("langues").valueStream().filter(l -> !texte(l, "langue").isEmpty())
				.map(l -> TexteCv.joindre(texte(l, "langue"), texte(l, "niveau"))).toList();
		List<String> competences = Stream.concat(contenu.path("competences").valueStream()
				.flatMap(groupe -> valeurs(groupe.path("elements")).stream()), valeurs(contenu.path("savoirEtre")).stream())
				.distinct().toList();

		return new Ats("PDF texte", cv.pages(), texte.nombreDeMots(), List.copyOf(problemes), regles,
				fiche, experiences, formations, langues, competences);
	}

	private static String sectionDateInvalide(JsonNode contenu) {
		for (String rubrique : List.of("experiences", "formations", "certifications")) {
			for (JsonNode ligne : contenu.path(rubrique)) {
				if (!CvPourAnalyse.dateAuFormatCv(texte(ligne, "debut"))
						|| !CvPourAnalyse.dateAuFormatCv(texte(ligne, "fin"))
						|| !CvPourAnalyse.dateAuFormatCv(texte(ligne, "date"))) {
					return rubrique;
				}
			}
		}
		return null;
	}

	private static String detailDates(String section) {
		if (section == null) {
			return null;
		}
		String libelle = section.equals("experiences") ? "expériences" : section;
		return "Une date des " + libelle + " n'est pas au format AAAA ou AAAA-MM.";
	}

	private static String detailCoordonnees(String email, String telephone) {
		if (email.isEmpty()) {
			return telephone.isEmpty() ? "L'e-mail et le téléphone manquent." : "L'e-mail manque.";
		}
		return telephone.isEmpty() ? "Le téléphone manque." : null;
	}

	private static String periode(JsonNode ligne, boolean ouverte, String langue) {
		String debut = texte(ligne, "debut");
		String fin = texte(ligne, "fin");
		if (debut.isEmpty()) {
			return fin;
		}
		if (ligne.path("enCours").asBoolean() || (ouverte && fin.isEmpty())) {
			return debut + ("EN".equals(langue) ? " – Present" : " – aujourd’hui");
		}
		return fin.isEmpty() ? debut : debut + " – " + fin;
	}

	private static String texte(JsonNode noeud, String champ) {
		return noeud.path(champ).stringValue("").strip();
	}

	private static String nonVide(String texte) {
		return texte.isEmpty() ? null : texte;
	}

	private static List<String> valeurs(JsonNode tableau) {
		return tableau.valueStream().map(v -> v.stringValue("").strip()).filter(v -> !v.isEmpty()).toList();
	}
}
