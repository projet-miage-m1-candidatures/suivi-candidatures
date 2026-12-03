package fr.miage.suivicandidatures.analyses;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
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
import fr.miage.suivicandidatures.commun.AccordDeGenre;
import tools.jackson.databind.JsonNode;

final class CalculScore {

	/**
	 * Poids de base, dans l'ordre des critères : exigences clés, mots exacts, lisibilité ATS, intitulé, résultats,
	 * compétences souhaitées. Un critère sans rien à évaluer (offre sans compétence souhaitée, sans mot-clé…) sort du calcul : son poids est réparti
	 * sur les autres au prorata, pour que le total reste sur 100 sans donner de points gratuits.
	 */
	private static final int[] POIDS = { 45, 10, 15, 10, 10, 10 };
	private static final int EXIGENCES = 0, MOTS_CLES = 1, ATS = 2, INTITULE = 3, RESULTATS = 4, ATOUTS = 5;
	private static final int OBJECTIF_RESULTATS = 40;
	// Un nombre isolé (pas collé à une lettre : « M1 », « Python3 », « bac+5 » ne comptent pas).
	private static final Pattern NOMBRE = Pattern.compile(
			"(?<![\\p{L}\\p{N}+])([+\\-−×x]?)(\\p{Nd}{1,3}(?:[\\u00a0\\u202f ]\\p{Nd}{3})+|\\p{Nd}+)(?:[,.]\\p{Nd}+)?",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern ANNEE = Pattern.compile("(?:19[5-9]\\d|20\\d{2})");
	private static final Pattern UNITE = Pattern.compile(
			"^\\s?(?:%|‰|€|\\$|£|k€|m€|k\\b|m\\b|x\\b|×|fois\\b|times\\b|pts?\\b|points?\\b)", Pattern.CASE_INSENSITIVE);
	// « 12 invitations », « 3 000 utilisateurs » : un nombre suivi d'un nom commun.
	private static final Pattern NOM_COMPTE = Pattern.compile("^\\s+(\\p{Ll}[\\p{L}’'-]*)");
	private static final Set<String> APRES_NON_RESULTAT = Set.of("an", "ans", "année", "années", "year", "years",
			"et", "and", "ou", "or", "à", "a", "de", "du", "des", "en", "in", "to");
	private static final Pattern AVANT_NON_RESULTAT = Pattern.compile(
			"(?<!\\p{L})(?:bac|niveau|level|rncp|version|java|python|php|angular|vue|react|node|ios|android|windows|m|l|s)\\s*\\+?\\s*$",
			Pattern.CASE_INSENSITIVE);
	private static final Set<String> MOTS_INTITULE_IGNORES = Set.of("alternance", "apprentissage", "stage",
			"stagiaire", "intern", "internship", "cdi", "cdd", "freelance", "junior", "senior");

	private CalculScore() {}

	static List<Critere> calculer(List<Exigence> exigences, List<GrilleOffre.Exigence> grille, Ats ats,
			String intitule, JsonNode cv) {
		List<Mesure> mesures = List.of(exigences("EXIGENCES", "Exigences clés", exigences, Importance.OBLIGATOIRE),
				motsCles(exigences, grille), ats(ats), intitule(ats.fiche().titre(), intitule), resultats(ats, cv),
				exigences("ATOUTS", "Compétences souhaitées", exigences, Importance.SOUHAITEE));
		int[] poids = repartir(mesures.stream().map(Mesure::evaluable).toList());
		return IntStream.range(0, mesures.size()).mapToObj(i -> critere(mesures.get(i), poids[i])).toList();
	}

	/**
	 * Points gagnés si l'exigence devenait prouvée avec les mots de l'offre : exigences, compétences souhaitées et mots exacts
	 * sont recalculés. Les autres critères ne changent pas (ils sont supposés évaluables).
	 */
	static int gain(List<Exigence> exigences, List<GrilleOffre.Exigence> grille, Exigence cible) {
		if (!evaluable(cible) || cible.statut() == Statut.PROUVEE) {
			return 0;
		}
		List<Exigence> apres = exigences.stream().map(e -> e == cible ? prouvee(e) : e).toList();
		return partDesExigences(apres, grille) - partDesExigences(exigences, grille);
	}

	private static int partDesExigences(List<Exigence> exigences, List<GrilleOffre.Exigence> grille) {
		Mesure cles = exigences("EXIGENCES", "", exigences, Importance.OBLIGATOIRE);
		Mesure mots = motsCles(exigences, grille);
		Mesure atouts = exigences("ATOUTS", "", exigences, Importance.SOUHAITEE);
		int[] poids = repartir(List.of(cles.evaluable(), mots.evaluable(), true, true, true, atouts.evaluable()));
		return points(cles.note(), poids[EXIGENCES]) + points(mots.note(), poids[MOTS_CLES])
				+ points(atouts.note(), poids[ATOUTS]);
	}

	private static Exigence prouvee(Exigence e) {
		return new Exigence(e.id(), e.libelle(), e.categorie(), e.importance(), Statut.PROUVEE, e.citation(), e.source(),
				List.of(), e.commentaire(), e.termesOffre(), e.variantes(), e.citations(), List.of(), e.duree());
	}

	/** Poids effectifs : ceux des critères non évaluables vont aux autres, au prorata (plus forts restes). */
	static int[] repartir(List<Boolean> evaluables) {
		int base = IntStream.range(0, POIDS.length).filter(evaluables::get).map(i -> POIDS[i]).sum();
		int[] poids = new int[POIDS.length];
		if (base == 0) {
			return poids;
		}
		double[] restes = new double[POIDS.length];
		int distribue = 0;
		for (int i = 0; i < POIDS.length; i++) {
			if (evaluables.get(i)) {
				double exact = POIDS[i] * 100.0 / base;
				poids[i] = (int) exact;
				restes[i] = exact - poids[i];
				distribue += poids[i];
			}
		}
		Integer[] ordre = IntStream.range(0, POIDS.length).boxed().toArray(Integer[]::new);
		Arrays.sort(ordre, Comparator.comparingDouble((Integer i) -> restes[i]).reversed());
		for (int k = 0; distribue < 100; k++, distribue++) {
			poids[ordre[k]]++;
		}
		return poids;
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

	static boolean evaluable(Exigence exigence) {
		return exigence.categorie() != Categorie.SAVOIR_ETRE;
	}

	static boolean compteDansLesMotsCles(Exigence exigence, GrilleOffre.Exigence definition) {
		return evaluable(exigence) && !exigence.termesOffre().isEmpty() && exigence.categorie() != Categorie.LANGUE
				&& definition.permis() == null && definition.niveauEtudesMin() == null;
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

	private static Mesure exigences(String code, String libelle, List<Exigence> exigences, Importance importance) {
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
		String vide = importance == Importance.SOUHAITEE ? "Aucune compétence souhaitée dans l'offre" : "Aucune exigence à évaluer";
		String total = statuts.isEmpty() ? vide : decimal(unites / 2.0) + " sur " + statuts.size() + " exigences";
		return new Mesure(code, libelle, !statuts.isEmpty(), ratio(unites, statuts.size() * 2L),
				statuts.stream().map(Statut::name).toList(), legende, lignes, total, List.of(), null);
	}

	private static Mesure motsCles(List<Exigence> exigences, List<GrilleOffre.Exigence> grille) {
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
				ligne("Compétences souhaitées trouvées", souhaitesTrouves, 1)).filter(l -> !l.nombre().equals("0")).toList();
		String total = poidsTotal == 0 ? "Aucun mot-clé à évaluer" : poidsTrouves + " sur " + poidsTotal + " (pondérés)";
		return binaire("MOTS_CLES", "Mots-clés exacts", poidsTotal > 0, ratio(poidsTrouves, poidsTotal),
				trouves, "Trouvés", "Absents", total, absents.stream().distinct().toList(), null, lignes);
	}

	private static Mesure ats(Ats ats) {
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
		return new Mesure("ATS", "Lisibilité ATS", true, note, List.of(), List.of(), lignes, note + " sur 100",
				ats.problemes().stream().map(RapportAnalyse.Probleme::titre).toList(), null);
	}

	private static Mesure intitule(String titreCv, String offre) {
		String titre = titreCv == null ? "" : titreCv;
		List<String> mots = RechercheTerme.mots(offre).stream().filter(mot -> {
			String normalise = RechercheTerme.normaliser(mot);
			return normalise.length() > 2 && !MOTS_INTITULE_IGNORES.contains(normalise);
		}).distinct().toList();
		List<Boolean> trouves = mots.stream()
				.map(mot -> new RechercheTerme(mot).trouve(titre) || AccordDeGenre.contient(titre, mot)).toList();
		long nombre = trouves.stream().filter(Boolean::booleanValue).count();
		boolean complet = new RechercheTerme(offre).trouve(titre) || AccordDeGenre.contient(titre, offre);
		List<String> details = new ArrayList<>();
		if (complet) {
			details.add("L’intitulé complet figure dans le titre du CV");
		}
		for (int i = 0; i < mots.size(); i++) {
			details.add(RechercheTerme.normaliser(mots.get(i)) + (trouves.get(i) ? " (repris)" : " (absent)"));
		}
		int note = complet ? 100 : mots.isEmpty() ? 0 : ratio(nombre, mots.size());
		String total = nombre + " sur " + mots.size() + " mots de l’intitulé";
		return binaire("INTITULE", "Intitulé du poste", complet || !mots.isEmpty(), note, trouves, "Repris", "Absents", total, details, null,
				lignesBinaires("Repris", "Absents", nombre, mots.size()));
	}

	private static Mesure resultats(Ats ats, JsonNode cv) {
		List<String> unites = Stream.concat(ats.experiences().stream().flatMap(e -> e.realisations().stream()),
				cv.path("projets").valueStream().map(p -> VerificationAnalyse.texte(p, "description")))
				.filter(Predicate.not(String::isBlank)).toList();
		List<Boolean> chiffrees = unites.stream().map(CalculScore::chiffree).toList();
		long nombre = chiffrees.stream().filter(Boolean::booleanValue).count();
		int note = unites.isEmpty() ? 0 : Math.min(100, ratio(100 * nombre, OBJECTIF_RESULTATS * (long) unites.size()));
		String total = unites.isEmpty() ? "Aucune réalisation ni projet à évaluer"
				: nombre + " sur " + unites.size() + " unités chiffrées";
		return binaire("RESULTATS", "Résultats mesurables", true, note, chiffrees, "Chiffrées", "Non chiffrées",
				total, List.of("Objectif de résultats chiffrés : " + OBJECTIF_RESULTATS + " %"), OBJECTIF_RESULTATS,
				lignesBinaires("Chiffrées", "Non chiffrées", nombre, unites.size()));
	}

	private static Mesure binaire(String code, String libelle, boolean evaluable, int note, List<Boolean> unites,
			String libellePositif, String libelleNegatif, String total, List<String> details, Integer objectif,
			List<LigneCalcul> lignes) {
		String negatif = objectif == null ? "MANQUANTE" : "VIDE";
		List<String> segments = unites.stream().sorted(Comparator.reverseOrder())
				.map(oui -> oui ? "PROUVEE" : negatif).toList();
		int nombre = (int) unites.stream().filter(Boolean::booleanValue).count();
		List<Ligne> legende = Stream.of(new Ligne("PROUVEE", nombre, libellePositif),
				new Ligne(negatif, unites.size() - nombre, libelleNegatif)).filter(l -> l.nombre() > 0).toList();
		return new Mesure(code, libelle, evaluable, note, segments, legende, lignes, total, details, objectif);
	}

	/**
	 * Un résultat chiffré : un pourcentage, un montant, un facteur (« ×3 »), une évolution (« +25 », « −40 % »)
	 * ou un nombre suivi d'un nom commun (« 12 invitations », « 3 000 utilisateurs »). Une année, un niveau
	 * (« M1 », « bac+5 »), une version (« Python 3 ») ou une durée en années ne comptent pas.
	 */
	static boolean chiffree(String texte) {
		var nombres = NOMBRE.matcher(texte);
		while (nombres.find()) {
			String apres = texte.substring(nombres.end());
			if (UNITE.matcher(apres).find()) {
				return true;
			}
			if (ANNEE.matcher(nombres.group(2)).matches()
					|| AVANT_NON_RESULTAT.matcher(texte.substring(0, nombres.start())).find()) {
				continue;
			}
			if (!nombres.group(1).isEmpty()) {
				return true;
			}
			var nom = NOM_COMPTE.matcher(apres);
			if (nom.find() && !APRES_NON_RESULTAT.contains(nom.group(1).toLowerCase(Locale.ROOT))) {
				return true;
			}
		}
		return false;
	}

	private static List<LigneCalcul> lignesBinaires(String positif, String negatif, long nombre, int total) {
		return Stream.of(ligne(positif, nombre, 1), ligne(negatif, total - nombre, 0))
				.filter(l -> !l.nombre().equals("0")).toList();
	}

	private static Critere critere(Mesure m, int poids) {
		int note = m.evaluable() ? m.note() : 0;
		int points = points(note, poids);
		List<String> calcul = new ArrayList<>();
		for (LigneCalcul ligne : m.lignes()) {
			calcul.add(ligne.nombre() + " " + ligne.libelle().toLowerCase(Locale.ROOT) + " "
					+ ligne.coefficient() + " = " + ligne.valeur());
		}
		calcul.add(m.total());
		calcul.add(m.evaluable() ? note + " / 100 × " + poids + " % → " + points + (points > 1 ? " points" : " point")
				: "Non évalué : son poids est réparti sur les autres critères");
		return new Critere(m.code(), m.libelle(), poids, note, points, List.copyOf(calcul), m.segments(), m.legende(),
				m.lignes(), m.total(), List.copyOf(m.details()), m.objectif());
	}

	/** Un critère avant pondération ; evaluable = false s'il n'y a rien à mesurer. */
	private record Mesure(String code, String libelle, boolean evaluable, int note, List<String> segments,
			List<Ligne> legende, List<LigneCalcul> lignes, String total, List<String> details, Integer objectif) {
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
