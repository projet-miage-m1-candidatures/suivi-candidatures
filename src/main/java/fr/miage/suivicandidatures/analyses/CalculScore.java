package fr.miage.suivicandidatures.analyses;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Ats;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Categorie;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Critere;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Gravite;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Importance;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Ligne;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.LigneCalcul;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Niveau;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import tools.jackson.databind.JsonNode;

final class CalculScore {

	private static final int POIDS_EXIGENCES = 35;
	private static final int POIDS_ATOUTS = 10;
	private static final int OBJECTIF_RESULTATS = 40;
	private static final Pattern NOMBRE = Pattern.compile("\\p{Nd}+(?:[,.]\\p{Nd}+)?");
	private static final Pattern ANNEE = Pattern.compile("(?:19[5-9]\\d|20\\d{2})");
	private static final Set<String> MOTS_INTITULE_IGNORES = Set.of("alternance", "apprentissage", "stage",
			"stagiaire", "intern", "internship", "cdi", "cdd", "freelance", "junior", "senior");

	private CalculScore() {}

	static List<Critere> calculer(List<Exigence> exigences, List<GrilleOffre.Exigence> grille, Ats ats,
			String intitule, JsonNode cv) {
		int poidsAtouts = poidsAtouts(exigences);
		Critere atouts = poidsAtouts == 0
				? critere("ATOUTS", "Atouts", 0, 0, List.of(), List.of(), List.of(),
						"Aucun atout demandé par l'offre", List.of(), null)
				: exigences("ATOUTS", "Atouts", poidsAtouts, exigences, Importance.SOUHAITEE);
		return List.of(
				exigences("EXIGENCES", "Exigences clés", POIDS_EXIGENCES + POIDS_ATOUTS - poidsAtouts,
						exigences, Importance.OBLIGATOIRE),
				motsCles(exigences, grille), ats(ats), intitule(ats.fiche().titre(), intitule),
				resultats(ats, cv), atouts);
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
		if (!evaluable(cible)) {
			return 0;
		}
		List<Statut> statuts = statuts(exigences, cible.importance());
		long total = statuts.size() * 2L;
		long unites = statuts.stream().mapToInt(CalculScore::demiUnites).sum();
		int poidsAtouts = poidsAtouts(exigences);
		int poids = cible.importance() == Importance.OBLIGATOIRE ? POIDS_EXIGENCES + POIDS_ATOUTS - poidsAtouts : poidsAtouts;
		return points(ratio(unites + 2 - demiUnites(cible.statut()), total), poids) - points(ratio(unites, total), poids);
	}

	static boolean evaluable(Exigence exigence) {
		return exigence.categorie() != Categorie.SAVOIR_ETRE;
	}

	static boolean compteDansLesMotsCles(Exigence exigence, GrilleOffre.Exigence definition) {
		return evaluable(exigence) && !exigence.termesOffre().isEmpty() && exigence.categorie() != Categorie.LANGUE
				&& definition.permis() == null && definition.niveauEtudesMin() == null;
	}

	private static int poidsAtouts(List<Exigence> exigences) {
		return exigences.stream().filter(CalculScore::evaluable).anyMatch(e -> e.importance() == Importance.SOUHAITEE)
				? POIDS_ATOUTS : 0;
	}

	private static List<Statut> statuts(List<Exigence> exigences, Importance importance) {
		return exigences.stream().filter(CalculScore::evaluable).filter(e -> e.importance() == importance)
				.map(Exigence::statut).sorted().toList();
	}

	private static int demiUnites(Statut statut) {
		return switch (statut) {
			case PROUVEE -> 2;
			case PARTIELLE -> 1;
			case MANQUANTE -> 0;
		};
	}

	private static Critere exigences(String code, String libelle, int poids, List<Exigence> exigences, Importance importance) {
		List<Statut> statuts = statuts(exigences, importance);
		List<Ligne> legende = new ArrayList<>();
		List<LigneCalcul> lignes = new ArrayList<>();
		for (Statut statut : Statut.values()) {
			int nombre = (int) statuts.stream().filter(statut::equals).count();
			if (nombre > 0) {
				String nom = switch (statut) {
					case PROUVEE -> "Prouvées";
					case PARTIELLE -> "Partielles";
					case MANQUANTE -> "Manquantes";
				};
				legende.add(new Ligne(statut.name(), nombre, nom));
				lignes.add(ligne(nom, nombre, demiUnites(statut) / 2.0));
			}
		}
		int unites = statuts.stream().mapToInt(CalculScore::demiUnites).sum();
		String total = statuts.isEmpty() ? "Aucune exigence à évaluer"
				: decimal(unites / 2.0) + " sur " + statuts.size() + " exigences";
		return critere(code, libelle, poids, ratio(unites, statuts.size() * 2L),
				statuts.stream().map(Statut::name).toList(), legende, lignes, total, List.of(), null);
	}

	private static Critere motsCles(List<Exigence> exigences, List<GrilleOffre.Exigence> grille) {
		int obligatoiresTrouves = 0;
		int souhaitesTrouves = 0;
		int poidsTotal = 0;
		List<Boolean> trouves = new ArrayList<>();
		List<String> absents = new ArrayList<>();
		for (int i = 0; i < exigences.size(); i++) {
			Exigence e = exigences.get(i);
			if (!compteDansLesMotsCles(e, grille.get(i))) {
				continue;
			}
			boolean obligatoire = e.importance() == Importance.OBLIGATOIRE;
			boolean trouve = e.termesAbsents().size() < e.termesOffre().size();
			poidsTotal += obligatoire ? 2 : 1;
			if (trouve) {
				if (obligatoire) {
					obligatoiresTrouves++;
				} else {
					souhaitesTrouves++;
				}
			}
			trouves.add(trouve);
			absents.addAll(e.termesAbsents());
		}
		int poidsTrouves = 2 * obligatoiresTrouves + souhaitesTrouves;
		List<LigneCalcul> lignes = Stream.of(ligne("Exigences clés trouvées", obligatoiresTrouves, 2),
				ligne("Atouts trouvés", souhaitesTrouves, 1)).filter(l -> !l.nombre().equals("0")).toList();
		String total = poidsTotal == 0 ? "Aucun mot-clé à évaluer" : poidsTrouves + " sur " + poidsTotal + " (pondérés)";
		return binaire("MOTS_CLES", "Mots-clés exacts", 20, ratio(poidsTrouves, poidsTotal),
				trouves, "Trouvés", "Absents", total, absents.stream().distinct().toList(), null, lignes);
	}

	private static Critere ats(Ats ats) {
		long bloquants = ats.problemes().stream().filter(p -> p.gravite() == Gravite.BLOQUANT).count();
		long genants = ats.problemes().stream().filter(p -> p.gravite() == Gravite.GENANT).count();
		List<LigneCalcul> lignes = new ArrayList<>();
		lignes.add(ligne("Note de départ", 100, 1));
		if (bloquants > 0) {
			lignes.add(ligne("Problèmes bloquants", bloquants, -30));
		}
		if (genants > 0) {
			lignes.add(ligne("Problèmes gênants", genants, -15));
		}
		int note = (int) Math.max(0, 100 - 30 * bloquants - 15 * genants);
		return critere("ATS", "Lisibilité ATS", 15, note, List.of(), List.of(), lignes, note + " sur 100",
				ats.problemes().stream().map(RapportAnalyse.Probleme::titre).toList(), null);
	}

	private static Critere intitule(String titreCv, String offre) {
		String titre = titreCv == null ? "" : titreCv;
		List<String> mots = RechercheTerme.mots(offre).stream().filter(mot -> {
			String normalise = RechercheTerme.normaliser(mot);
			return normalise.length() > 2 && !MOTS_INTITULE_IGNORES.contains(normalise);
		}).distinct().toList();
		List<Boolean> trouves = mots.stream().map(mot -> new RechercheTerme(mot).trouve(titre)).toList();
		long nombre = trouves.stream().filter(Boolean::booleanValue).count();
		boolean complet = new RechercheTerme(offre).trouve(titre);
		List<String> details = new ArrayList<>();
		if (complet) {
			details.add("L’intitulé complet figure dans le titre du CV");
		}
		for (int i = 0; i < mots.size(); i++) {
			details.add(RechercheTerme.normaliser(mots.get(i)) + (trouves.get(i) ? " (repris)" : " (absent)"));
		}
		int note = complet ? 100 : mots.isEmpty() ? 0 : ratio(nombre, mots.size());
		String total = nombre + " sur " + mots.size() + " mots de l’intitulé";
		return binaire("INTITULE", "Intitulé du poste", 10, note, trouves, "Repris", "Absents", total, details, null,
				lignesBinaires("Repris", "Absents", nombre, mots.size()));
	}

	private static Critere resultats(Ats ats, JsonNode cv) {
		List<String> unites = Stream.concat(ats.experiences().stream().flatMap(e -> e.realisations().stream()),
				cv.path("projets").valueStream().map(p -> VerificationAnalyse.texte(p, "description")))
				.filter(Predicate.not(String::isBlank)).toList();
		List<Boolean> chiffrees = unites.stream().map(unite -> NOMBRE.matcher(unite).results()
				.anyMatch(n -> !ANNEE.matcher(n.group()).matches())).toList();
		long nombre = chiffrees.stream().filter(Boolean::booleanValue).count();
		int note = unites.isEmpty() ? 0 : Math.min(100, ratio(100 * nombre, OBJECTIF_RESULTATS * (long) unites.size()));
		String total = unites.isEmpty() ? "Aucune réalisation ni projet à évaluer"
				: nombre + " sur " + unites.size() + " unités chiffrées";
		return binaire("RESULTATS", "Résultats mesurables", 10, note, chiffrees, "Chiffrées", "Non chiffrées",
				total, List.of("Objectif de résultats chiffrés : " + OBJECTIF_RESULTATS + " %"), OBJECTIF_RESULTATS,
				lignesBinaires("Chiffrées", "Non chiffrées", nombre, unites.size()));
	}

	private static Critere binaire(String code, String libelle, int poids, int note, List<Boolean> unites,
			String libellePositif, String libelleNegatif, String total, List<String> details, Integer objectif,
			List<LigneCalcul> lignes) {
		String negatif = objectif == null ? "MANQUANTE" : "VIDE";
		List<String> segments = unites.stream().sorted(Comparator.reverseOrder())
				.map(oui -> oui ? "PROUVEE" : negatif).toList();
		int nombre = (int) unites.stream().filter(Boolean::booleanValue).count();
		List<Ligne> legende = Stream.of(new Ligne("PROUVEE", nombre, libellePositif),
				new Ligne(negatif, unites.size() - nombre, libelleNegatif)).filter(l -> l.nombre() > 0).toList();
		return critere(code, libelle, poids, note, segments, legende, lignes, total, details, objectif);
	}

	private static List<LigneCalcul> lignesBinaires(String positif, String negatif, long nombre, int total) {
		return Stream.of(ligne(positif, nombre, 1), ligne(negatif, total - nombre, 0))
				.filter(l -> !l.nombre().equals("0")).toList();
	}

	private static Critere critere(String code, String libelle, int poids, int note, List<String> segments,
			List<Ligne> legende, List<LigneCalcul> lignes, String total, List<String> details, Integer objectif) {
		int points = points(note, poids);
		List<String> calcul = new ArrayList<>();
		for (LigneCalcul ligne : lignes) {
			calcul.add(ligne.nombre() + " " + ligne.libelle().toLowerCase(Locale.ROOT) + " "
					+ ligne.coefficient() + " = " + ligne.valeur());
		}
		calcul.add(total);
		calcul.add(note + " / 100 × " + poids + " % → " + points + (points > 1 ? " points" : " point"));
		return new Critere(code, libelle, poids, note, points, List.copyOf(calcul), segments, legende, lignes,
				total, List.copyOf(details), objectif);
	}

	private static LigneCalcul ligne(String libelle, long nombre, double coefficient) {
		return new LigneCalcul(libelle, Long.toString(nombre), "× " + decimal(coefficient), decimal(nombre * coefficient));
	}

	private static String decimal(double valeur) {
		return BigDecimal.valueOf(valeur).stripTrailingZeros().toPlainString().replace('.', ',');
	}

	private static int ratio(long nombre, long total) {
		return total == 0 ? 100 : (int) Math.round(100.0 * nombre / total);
	}

	private static int points(int note, int poids) {
		return (int) Math.round(note * poids / 100.0);
	}
}
