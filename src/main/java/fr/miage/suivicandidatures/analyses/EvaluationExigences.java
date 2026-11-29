package fr.miage.suivicandidatures.analyses;

import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.LISTEE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.MANQUANTE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.PARTIELLE;
import static fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut.PROUVEE;
import static fr.miage.suivicandidatures.analyses.VerificationAnalyse.texte;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import fr.miage.suivicandidatures.analyses.RapportAnalyse.Citation;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Exigence;
import fr.miage.suivicandidatures.analyses.RapportAnalyse.Statut;
import tools.jackson.databind.JsonNode;

final class EvaluationExigences {

	private static final List<String> ETUDES = List.of("CAP|BEP", "bac|baccalauréat",
			"BTS|DUT|DEUST|bac+2|RNCP niveau 5", "licence|bachelor|BUT|bac+3|RNCP niveau 6",
			"master|MSc|MBA|ingénieur|M2|bac+5|RNCP niveau 7", "doctorat|PhD|bac+8");
	private static final List<List<RechercheTerme>> DIPLOMES = ETUDES.stream()
			.map(niveau -> Stream.of(niveau.split("\\|")).map(RechercheTerme::new).toList()).toList();
	private static final Map<String, List<String>> PERMIS_INCLUS = Map.ofEntries(
			Map.entry("A", List.of("A2", "A1", "AM")), Map.entry("A2", List.of("A1", "AM")),
			Map.entry("A1", List.of("AM")), Map.entry("B", List.of("AM")), Map.entry("BE", List.of("B", "AM")),
			Map.entry("C1", List.of("B")), Map.entry("C1E", List.of("C1", "BE", "B")),
			Map.entry("C", List.of("C1", "B")), Map.entry("CE", List.of("C", "C1E", "C1", "BE", "B")),
			Map.entry("D1", List.of("B")), Map.entry("D1E", List.of("D1", "BE", "B")),
			Map.entry("D", List.of("D1", "B")), Map.entry("DE", List.of("D", "D1E", "D1", "BE", "B")));

	private static final Pattern CECRL = Pattern.compile("(?<![\\p{L}\\p{N}])[abc][12](?![\\p{L}\\p{N}])");
	private static final Pattern TOEIC = Pattern.compile("\\btoeic\\s*:?\\s*(\\d{3,4})(?!\\d)");
	private static final Pattern IELTS = Pattern.compile("\\bielts\\s*:?\\s*(\\d(?:[.,]\\d)?)(?!\\d)");
	private static final List<String> LIBELLES_LANGUE = List.of(
			"", "débutant|notions|élémentaire|basic|beginner|elementary",
			"intermédiaire|scolaire|intermediate|pre-intermediate",
			"avancé|professionnel|opérationnel|bon niveau|upper-intermediate|advanced|professional|working proficiency",
			"courant|très bon|fluent|full professional proficiency",
			"bilingue|natif|langue maternelle|bilingual|native");
	private static final List<NiveauLangue> NIVEAUX_LIBRES = java.util.stream.IntStream.range(1, LIBELLES_LANGUE.size())
			.boxed().flatMap(i -> Stream.of(LIBELLES_LANGUE.get(i).split("\\|")).map(terme -> new NiveauLangue(terme, i)))
			.sorted(Comparator.comparingInt((NiveauLangue n) -> n.terme().length()).reversed()).toList();

	private final JsonNode cv;
	private final TexteCv texteCv;
	private final YearMonth moisCalcul;

	EvaluationExigences(JsonNode cv, TexteCv texteCv, LocalDate dateCalcul) {
		this.cv = cv;
		this.texteCv = texteCv;
		this.moisCalcul = YearMonth.from(dateCalcul);
	}

	Exigence evaluer(int index, GrilleOffre.Exigence exigence) {
		List<RechercheTerme> termes = Stream.concat(exigence.termesOffre().stream(), exigence.variantes().stream())
				.map(RechercheTerme::new).toList();
		List<Preuve> preuves = new ArrayList<>();
		Statut statut = switch (exigence.categorie()) {
			case OUTIL, COMPETENCE -> {
				experiences(termes, preuves);
				projets(termes, preuves);
				profil(termes, PARTIELLE, true, preuves);
				rubrique("formations", "Formation", List.of("description"), termes, PARTIELLE, preuves);
				rubrique("certifications", "Certifications", List.of("nom"), termes, PARTIELLE, preuves);
				for (JsonNode groupe : cv.path("competences")) {
					String nom = texte(groupe, "groupe");
					relever(groupe, List.of("groupe", "elements"), TexteCv.joindre("Compétences", nom), termes,
							LISTEE, preuves);
				}
				relever(cv.path("savoirEtre"), "Savoir-être", termes, LISTEE, preuves);
				yield meilleur(preuves);
			}
			case FORMATION -> formation(exigence, termes, preuves);
			case EXPERIENCE -> experience(exigence, termes, preuves);
			case LANGUE -> langue(exigence, termes, preuves);
			case SAVOIR_ETRE -> {
				experiences(termes, preuves);
				projets(termes, preuves);
				profil(termes, PARTIELLE, false, preuves);
				relever(cv.path("savoirEtre"), "Savoir-être", termes, PARTIELLE, preuves);
				relever(cv.path("centresInteret"), "Centres d’intérêt", termes, PARTIELLE, preuves);
				yield meilleur(preuves);
			}
			case METHODE, AUTRE -> throw new IllegalArgumentException("Catégorie historique");
		};
		List<Citation> citations = preuves.stream().sorted(Comparator.comparing(Preuve::statut))
				.map(Preuve::citation).distinct().limit(3).toList();
		Citation premiere = citations.isEmpty() ? null : citations.getFirst();
		List<String> absents = exigence.termesOffre().stream().filter(t -> !texteCv.contientMotCle(t)).toList();
		return new Exigence("e" + (index + 1), exigence.libelle(), exigence.categorie(), exigence.importance(), statut,
				premiere == null ? null : premiere.texte(), premiere == null ? null : premiere.section(), absents, "",
				exigence.termesOffre(), exigence.variantes(), citations, absents);
	}

	private Statut formation(GrilleOffre.Exigence exigence, List<RechercheTerme> termes, List<Preuve> preuves) {
		if (exigence.permis() != null) {
			for (JsonNode permis : cv.path("identite").path("permis")) {
				String code = permis.stringValue("");
				if (code.equals(exigence.permis()) || PERMIS_INCLUS.getOrDefault(code, List.of()).contains(exigence.permis())) {
					preuves.add(new Preuve(PROUVEE, new Citation("Profil", "Permis " + code)));
				}
			}
		} else if (exigence.niveauEtudesMin() != null) {
			int minimum = GrilleOffre.NIVEAUX_ETUDES.indexOf(exigence.niveauEtudesMin());
			List<RechercheTerme> domaines = exigence.domaines().stream().map(RechercheTerme::new).toList();
			for (JsonNode f : cv.path("formations")) {
				String diplome = texte(f, "diplome");
				int niveau = niveauDiplome(diplome);
				if (niveau == -1 || niveau < minimum - 1) {
					continue;
				}
				String domaine = TexteCv.joindre(TexteCv.joindre(diplome, texte(f, "mention")), texte(f, "description"));
				boolean specialise = domaines.isEmpty() || trouve(domaines, domaine);
				Statut statut = niveau >= minimum && specialise ? PROUVEE : PARTIELLE;
				preuves.add(new Preuve(statut, new Citation("Formation", diplome)));
				if (!domaines.isEmpty()) {
					relever(f, List.of("mention", "description"), "Formation", domaines, statut, preuves);
				}
			}
		} else {
			rubrique("formations", "Formation", List.of("diplome", "etablissement", "mention", "description"),
					termes, PROUVEE, preuves);
			rubrique("certifications", "Certifications", List.of("nom", "organisme"), termes, PROUVEE, preuves);
			profil(termes, PARTIELLE, true, preuves);
		}
		return meilleur(preuves);
	}

	private Statut experience(GrilleOffre.Exigence exigence, List<RechercheTerme> termes, List<Preuve> preuves) {
		if (exigence.anneesMin() == null) {
			experiences(termes, preuves);
			projets(termes, preuves);
			profil(termes, PARTIELLE, true, preuves);
			return meilleur(preuves);
		}

		List<Periode> totales = new ArrayList<>();
		List<Periode> pertinentes = new ArrayList<>();
		boolean correspondance = false;
		for (JsonNode e : cv.path("experiences")) {
			List<Preuve> locales = new ArrayList<>();
			releverExperience(e, termes, locales);
			preuves.addAll(locales);
			Statut meilleur = meilleur(locales);
			correspondance |= meilleur == PROUVEE;
			Periode periode = periode(e);
			if (periode != null) {
				totales.add(periode);
				if (termes.isEmpty() || meilleur == PROUVEE) {
					pertinentes.add(periode);
				}
			}
		}
		long minimum = 12L * exigence.anneesMin();
		long mois = duree(pertinentes);
		if (mois >= minimum) {
			return PROUVEE;
		}
		// La durée totale garde la valeur partielle si une mention est ajoutée à une période courte.
		if (mois * 2 >= minimum || duree(totales) >= minimum) {
			return PARTIELLE;
		}
		return !correspondance && meilleur(preuves) == LISTEE ? LISTEE : MANQUANTE;
	}

	private Statut langue(GrilleOffre.Exigence exigence, List<RechercheTerme> termes, List<Preuve> preuves) {
		int minimum = GrilleOffre.NIVEAUX_LANGUE.indexOf(exigence.niveauMin() == null ? "" : exigence.niveauMin());
		for (JsonNode langue : cv.path("langues")) {
			String nom = texte(langue, "langue");
			if (trouve(termes, nom)) {
				String libelle = texte(langue, "niveau");
				int niveau = niveauLangue(libelle.isBlank() ? nom : libelle);
				Statut statut = minimum < 0 || niveau >= minimum ? PROUVEE
						: niveau < 0 || minimum - niveau == 1 ? PARTIELLE : LISTEE;
				preuves.add(new Preuve(statut, new Citation("Langues", TexteCv.joindre(nom, libelle))));
			}
		}
		relever(cv.path("profil"), "Profil", termes, PARTIELLE, preuves);
		return meilleur(preuves);
	}

	private static int niveauDiplome(String diplome) {
		for (int i = DIPLOMES.size() - 1; i >= 0; i--) {
			if (trouve(DIPLOMES.get(i), diplome)) {
				return i;
			}
		}
		return -1;
	}

	private static int niveauLangue(String libelle) {
		String normalise = RechercheTerme.normaliser(libelle);
		var cecrl = CECRL.matcher(normalise);
		if (cecrl.find()) {
			return (cecrl.group().charAt(0) - 'a') * 2 + cecrl.group().charAt(1) - '1';
		}
		var toeic = TOEIC.matcher(normalise);
		if (toeic.find()) {
			int score = Integer.parseInt(toeic.group(1));
			return score >= 945 ? 4 : score >= 785 ? 3 : score >= 550 ? 2 : -1;
		}
		var ielts = IELTS.matcher(normalise);
		if (ielts.find()) {
			double score = Double.parseDouble(ielts.group(1).replace(',', '.'));
			return score >= 8.5 ? 5 : score >= 7 ? 4 : score >= 5.5 ? 3 : score >= 4 ? 2 : -1;
		}
		return NIVEAUX_LIBRES.stream().filter(n -> n.recherche().trouve(libelle))
				.mapToInt(NiveauLangue::niveau).findFirst().orElse(-1);
	}

	private Periode periode(JsonNode e) {
		YearMonth debut = mois(texte(e, "debut"));
		String finBrute = texte(e, "fin");
		YearMonth fin = e.path("enCours").asBoolean() || finBrute.isEmpty() ? moisCalcul : mois(finBrute);
		if (debut == null || fin == null) {
			return null;
		}
		fin = fin.isAfter(moisCalcul) ? moisCalcul : fin;
		return debut.isBefore(fin) ? new Periode(debut, fin) : null;
	}

	private static YearMonth mois(String date) {
		try {
			return YearMonth.parse(date.length() == 4 ? date + "-01" : date);
		} catch (DateTimeParseException invalide) {
			return null;
		}
	}

	private static long duree(List<Periode> periodes) {
		long total = 0;
		YearMonth fin = null;
		for (Periode p : periodes.stream().sorted(Comparator.comparing(Periode::debut)).toList()) {
			if (fin == null || p.fin().isAfter(fin)) {
				YearMonth debut = fin == null || p.debut().isAfter(fin) ? p.debut() : fin;
				total += ChronoUnit.MONTHS.between(debut, p.fin());
				fin = p.fin();
			}
		}
		return total;
	}

	private void experiences(List<RechercheTerme> termes, List<Preuve> preuves) {
		cv.path("experiences").forEach(e -> releverExperience(e, termes, preuves));
	}

	private static void releverExperience(JsonNode e, List<RechercheTerme> termes, List<Preuve> preuves) {
		relever(e, List.of("poste", "description", "realisations"), TexteCv.joindre("Expérience", texte(e, "entreprise")),
				termes, PROUVEE, preuves);
	}

	private void projets(List<RechercheTerme> termes, List<Preuve> preuves) {
		for (JsonNode projet : cv.path("projets")) {
			relever(projet, List.of("titre", "description"), TexteCv.joindre("Projet", texte(projet, "titre")),
					termes, PROUVEE, preuves);
		}
	}

	private void profil(List<RechercheTerme> termes, Statut statut, boolean avecTitre, List<Preuve> preuves) {
		relever(cv.path("profil"), "Profil", termes, statut, preuves);
		if (avecTitre) {
			relever(cv.path("identite").path("titre"), "Profil", termes, statut, preuves);
		}
	}

	private void rubrique(String cle, String section, List<String> champs, List<RechercheTerme> termes,
			Statut statut, List<Preuve> preuves) {
		cv.path(cle).forEach(ligne -> relever(ligne, champs, section, termes, statut, preuves));
	}

	private static void relever(JsonNode ligne, List<String> champs, String section, List<RechercheTerme> termes,
			Statut statut, List<Preuve> preuves) {
		champs.forEach(champ -> relever(ligne.path(champ), section, termes, statut, preuves));
	}

	private static void relever(JsonNode noeud, String section, List<RechercheTerme> termes,
			Statut statut, List<Preuve> preuves) {
		if (noeud.isArray()) {
			noeud.forEach(v -> relever(v, section, termes, statut, preuves));
		} else if (noeud.isString()) {
			for (String passage : RechercheTerme.passages(noeud.stringValue())) {
				if (trouve(termes, passage)) {
					Statut valeur = RechercheTerme.apprentissage(passage) ? LISTEE : statut;
					preuves.add(new Preuve(valeur, new Citation(section, passage)));
				}
			}
		}
	}

	private static boolean trouve(List<RechercheTerme> termes, String texte) {
		return termes.stream().anyMatch(terme -> terme.trouve(texte));
	}

	private static Statut meilleur(List<Preuve> preuves) {
		return preuves.stream().map(Preuve::statut).min(Comparator.naturalOrder()).orElse(MANQUANTE);
	}

	private record Preuve(Statut statut, Citation citation) {}
	private record Periode(YearMonth debut, YearMonth fin) {}
	private record NiveauLangue(String terme, int niveau, RechercheTerme recherche) {
		NiveauLangue(String terme, int niveau) {
			this(terme, niveau, new RechercheTerme(terme));
		}
	}
}
