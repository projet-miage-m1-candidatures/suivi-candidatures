package fr.miage.suivicandidatures.analyses;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Ats;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Critere;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.MotCle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Niveau;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Regle;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;

final class CalculScore {

	private static final int POIDS_EXIGENCES = 35;
	private static final int POIDS_ATOUTS = 10;
	private static final Pattern NOMBRE = Pattern.compile("\\p{Nd}");

	private CalculScore() {}

	static List<Critere> calculer(List<Exigence> exigences, List<MotCle> motsCles, Ats ats, String intitule) {
		long presents = motsCles.stream().filter(MotCle::present).count();
		long respectees = ats.regles().stream().filter(Regle::respectee).count();
		List<String> realisations = ats.experiences().stream().flatMap(e -> e.realisations().stream()).toList();
		long chiffrees = realisations.stream().filter(texte -> NOMBRE.matcher(texte).find()).count();
		int noteRealisations = realisations.isEmpty() ? 0 : Math.min(100, ratio(chiffrees * 2, realisations.size()));
		return List.of(
				exigences("EXIGENCES", "Exigences clés", POIDS_EXIGENCES, compte(exigences, Importance.OBLIGATOIRE)),
				proportion("MOTS_CLES", "Mots-clés exacts", 20, presents, motsCles.size(),
						quantite(presents, "mot-clé présent", "mots-clés présents")),
				proportion("ATS", "Lisibilité ATS", 15, respectees, ats.regles().size(),
						quantite(respectees, "règle respectée", "règles respectées")),
				intitule(ats.fiche().titre(), intitule),
				critere("RESULTATS", "Résultats mesurables", 10, noteRealisations,
						List.of(quantite(chiffrees, "réalisation chiffrée", "réalisations chiffrées")
								+ " sur " + realisations.size(), "Objectif : 50 %")),
				exigences("ATOUTS", "Atouts", POIDS_ATOUTS, compte(exigences, Importance.SOUHAITEE)));
	}

	static int total(List<Critere> details) {
		return details.stream().mapToInt(Critere::points).sum();
	}

	static Niveau niveau(int score) {
		if (score >= 75) {
			return Niveau.PRET;
		}
		return score >= 50 ? Niveau.A_RENFORCER : Niveau.A_RETRAVAILLER;
	}

	static int gain(List<Exigence> exigences, Exigence cible) {
		Bilan bilan = compte(exigences, cible.importance());
		int poids = cible.importance() == Importance.OBLIGATOIRE ? POIDS_EXIGENCES : POIDS_ATOUTS;
		int bonus = 2 - valeurDoublee(cible.statut());
		return points(ratio(bilan.valeurDoublee() + bonus, 2 * bilan.total()), poids) - points(bilan.note(), poids);
	}

	private static Bilan compte(List<Exigence> exigences, Importance importance) {
		int prouvees = 0;
		int partielles = 0;
		int manquantes = 0;
		for (Exigence exigence : exigences) {
			if (exigence.importance() == importance) {
				switch (exigence.statut()) {
					case PROUVEE -> prouvees++;
					case PARTIELLE -> partielles++;
					case MANQUANTE -> manquantes++;
				}
			}
		}
		return new Bilan(prouvees, partielles, manquantes);
	}

	private static int valeurDoublee(Statut statut) {
		return switch (statut) {
			case PROUVEE -> 2;
			case PARTIELLE -> 1;
			case MANQUANTE -> 0;
		};
	}

	private static Critere exigences(String code, String libelle, int poids, Bilan bilan) {
		if (bilan.total() == 0) {
			return critere(code, libelle, poids, bilan.note(), List.of("Aucune exigence à évaluer"));
		}
		String valeur = bilan.valeurDoublee() / 2 + (bilan.valeurDoublee() % 2 == 0 ? "" : ",5");
		String calcul = quantite(bilan.prouvees(), "prouvée", "prouvées") + " × 1 + "
				+ quantite(bilan.partielles(), "partielle", "partielles") + " × 0,5 + "
				+ quantite(bilan.manquantes(), "manquante", "manquantes") + " × 0";
		return critere(code, libelle, poids, bilan.note(), List.of(calcul, valeur + " sur " + bilan.total()));
	}

	private static Critere proportion(String code, String libelle, int poids, long nombre, long total, String libelleNombre) {
		String calcul = total == 0 ? "Aucun élément à évaluer" : libelleNombre + " sur " + total;
		return critere(code, libelle, poids, ratio(nombre, total), List.of(calcul));
	}

	private static String quantite(long nombre, String singulier, String pluriel) {
		return nombre + " " + (nombre > 1 ? pluriel : singulier);
	}

	private static Critere intitule(String titreCv, String offre) {
		String titre = titreCv == null ? "" : TexteCv.normaliser(titreCv);
		Set<String> motsOffre = new HashSet<>(TexteCv.mots(offre));
		Set<String> communs = new HashSet<>(TexteCv.mots(titre));
		communs.retainAll(motsOffre);
		int note = titre.contains(TexteCv.normaliser(offre)) ? 100
				: !motsOffre.isEmpty() && communs.size() * 2 >= motsOffre.size() ? 50 : 0;
		return critere("INTITULE", "Intitulé du poste", 10, note, List.of(note == 100
				? "L'intitulé complet figure dans le titre du CV"
				: quantite(communs.size(), "mot de l'intitulé repris", "mots de l'intitulé repris") + " sur " + motsOffre.size()));
	}

	private static Critere critere(String code, String libelle, int poids, int note, List<String> calcul) {
		int points = points(note, poids);
		List<String> lignes = java.util.stream.Stream.concat(calcul.stream(),
				java.util.stream.Stream.of(note + " / 100 × " + poids + " % → " + quantite(points, "point", "points"))).toList();
		return new Critere(code, libelle, poids, note, points, lignes);
	}

	private static int ratio(long nombre, long total) {
		return total == 0 ? 100 : (int) Math.round(100.0 * nombre / total);
	}

	private static int points(int note, int poids) {
		return (int) Math.round(note * poids / 100.0);
	}

	private record Bilan(int prouvees, int partielles, int manquantes) {
		int total() {
			return prouvees + partielles + manquantes;
		}

		int valeurDoublee() {
			return 2 * prouvees + partielles;
		}

		int note() {
			return ratio(valeurDoublee(), 2 * total());
		}
	}
}
