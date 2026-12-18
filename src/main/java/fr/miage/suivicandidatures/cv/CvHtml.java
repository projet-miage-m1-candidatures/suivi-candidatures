package fr.miage.suivicandidatures.cv;

import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toMap;
import static fr.miage.suivicandidatures.cv.ContenuCv.sansEspacesAuxBords;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@Component
class CvHtml {

	/** Titres par défaut, en français puis en anglais (comme TEXTES, cv-rendu.js) ; un CV peut les remplacer (ContenuCv.titres). */
	private static final Map<String, List<String>> TITRES = Map.of(
			"profil", List.of("Profil", "Profile"),
			"competences", List.of("Compétences", "Skills"),
			"experiences", List.of("Expériences", "Experience"),
			"projets", List.of("Projets", "Projects"),
			"formations", List.of("Formation", "Education"),
			"certifications", List.of("Certifications", "Certifications"),
			"langues", List.of("Langues", "Languages"),
			"centresInteret", List.of("Centres d’intérêt", "Interests"),
			"languesEtInterets", List.of("Langues et centres d’intérêt", "Languages and interests"));
	private static final Pattern SCHEMA = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:");
	private static final Pattern HTTP = Pattern.compile("^https?://", Pattern.CASE_INSENSITIVE);
	private static final Pattern HORS_ADRESSE_COURTE = Pattern.compile("^https?://(?:www\\.)?|/$", Pattern.CASE_INSENSITIVE);
	private static final Pattern SEPARATEURS_TELEPHONE = Pattern.compile("[\\s.-]");
	private static final Pattern TELEPHONE_FRANCAIS = Pattern.compile("(0|\\+33)([1-9])(\\d{2})(\\d{2})(\\d{2})(\\d{2})");

	private final SpringTemplateEngine moteur;
	private final String css;

	CvHtml(SpringTemplateEngine moteur) throws IOException {
		this.moteur = moteur;
		css = new ClassPathResource("static/cv-modeles.css").getContentAsString(StandardCharsets.UTF_8);
	}

	String rendre(Cv cv) {
		return rendre(cv, null);
	}

	/** photo : l'image JPEG de l'en-tête avec photo (EnteteCv), null sans photo ; l'en-tête reste alors aligné à gauche. */
	String rendre(Cv cv, byte[] photo) {
		ContenuCv contenu = cv.getContenu();
		ContenuCv.Identite identite = contenu.identite();
		boolean anglais = cv.getLangue() == LangueCv.EN;
		Context contexte = new Context(anglais ? Locale.ENGLISH : Locale.FRENCH);
		contexte.setVariable("anglais", anglais);
		contexte.setVariable("langue", anglais ? "en" : "fr");
		contexte.setVariable("titreCv", cv.getTitre());
		String interligne = cv.getInterligne() == InterligneCv.NORMAL ? ""
				: " interligne-" + cv.getInterligne().name().toLowerCase(Locale.ROOT);
		contexte.setVariable("classeCv", "cv " + cv.getModele().classesCss() + cv.getEntete().classeCss() + interligne);
		contexte.setVariable("photo", photo == null || !cv.getEntete().avecPhoto() ? null
				: "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(photo));
		contexte.setVariable("photoADroite", cv.getEntete() == EnteteCv.PHOTO_DROITE);
		contexte.setVariable("styleCv", "font-size: %s; --cv-police: %s; --cv-titres: %s; --cv-texte: %s;"
				.formatted(cv.getTaille().css(), cv.getPolice().familleCss(), cv.getCouleur().titres(), cv.getCouleur().texte()));
		String separateur = ModeleCv.SEPARATEUR;
		contexte.setVariable("sep", separateur);
		contexte.setVariable("css", css);
		contexte.setVariable("nom", siRenseigne(identite.nomComplet()));
		contexte.setVariable("posteVise", siRenseigne(identite.titre()));
		contexte.setVariable("profil", siRenseigne(contenu.profil()));
		contexte.setVariable("contact", contact(identite));
		contexte.setVariable("titres", TITRES.entrySet().stream().collect(toMap(Map.Entry::getKey, titre -> {
			String choisi = contenu.titres().get(titre.getKey());
			return renseigne(choisi) ? sansEspacesAuxBords(choisi) : titre.getValue().get(anglais ? 1 : 0);
		})));
		contexte.setVariable("complements", complements(contenu, anglais, separateur));
		contexte.setVariable("experiences", contenu.experiences().stream()
				.filter(e -> renseigne(e.poste()) || renseigne(e.entreprise()))
				.sorted(Comparator.comparing((ContenuCv.Experience e) -> DatesCv.cleChronologique(e.debut(), e.fin())).reversed())
				.map(e -> new Experience(e.poste(), siRenseigne(e.entreprise()), siRenseigne(e.lieu()),
						periode(e.debut(), e.fin(), e.enCours(), true, anglais),
						siRenseigne(e.description()), e.realisations().stream().map(ContenuCv::sansEspacesAuxBords)
						.filter(r -> !r.isEmpty()).toList()))
				.toList());
		contexte.setVariable("projets", contenu.projets().stream().filter(p -> renseigne(p.titre()))
				.map(p -> new Projet(p.titre(), adresseWeb(p.lien()), periode(p.debut(), p.fin(), p.enCours(), false, anglais),
						siRenseigne(p.description()))).toList());
		contexte.setVariable("formations", contenu.formations().stream().filter(f -> renseigne(f.diplome()))
				.sorted(Comparator.comparing((ContenuCv.Formation f) -> DatesCv.cleChronologique(f.debut(), f.fin())).reversed())
				.map(f -> new Formation(f.diplome(), siRenseigne(f.etablissement()), siRenseigne(f.lieu()), siRenseigne(f.mention()),
						periode(f.debut(), f.fin(), f.enCours(), false, anglais), siRenseigne(f.description()),
						f.points().stream().filter(p -> renseigne(p.texte()))
								.map(p -> new Point(siRenseigne(p.theme()), sansEspacesAuxBords(p.texte()))).toList()))
				.toList());
		contexte.setVariable("certifications", contenu.certifications().stream().filter(c -> renseigne(c.nom()))
				.map(c -> new Certification(c.nom(), siRenseigne(c.organisme()),
						DatesCv.formaterDate(sansEspacesAuxBords(c.date()), anglais), adresseWeb(c.lien())))
				.toList());
		contexte.setVariable("competences", contenu.competences().stream().filter(g -> !g.elements().isEmpty())
				.map(g -> new Groupe(siRenseigne(g.groupe()), String.join(", ", g.elements())))
				.toList());
		contexte.setVariable("savoirEtre", contenu.savoirEtre().stream().filter(CvHtml::renseigne).collect(joining(", ")));
		String langues = contenu.langues().stream().filter(l -> renseigne(l.langue()))
				.map(l -> renseigne(l.niveau()) ? l.langue() + " (" + l.niveau() + ")" : l.langue())
				.collect(joining(separateur));
		String interets = contenu.centresInteret().stream().filter(CvHtml::renseigne).collect(joining(separateur));
		contexte.setVariable("langues", langues);
		contexte.setVariable("interets", interets);
		// Les sections dans l'ordre du CV, par nom de fragment (sections.html) ; le profil reste en tête.
		boolean regrouper = !langues.isEmpty() && !interets.isEmpty();
		contexte.setVariable("sections", fragments(cv.getOrdreSections(), regrouper));
		return moteur.process("cv/cv", contexte);
	}

	/** Langues et centres d'intérêt remplis forment une seule section, à la place des langues. */
	private static List<String> fragments(List<String> sections, boolean regrouper) {
		return regrouper ? sections.stream().filter(s -> !s.equals("centresInteret"))
				.map(s -> s.equals("langues") ? "languesEtInterets" : s).toList() : sections;
	}

	private static String periode(String debut, String fin, boolean enCours, boolean ouverte, boolean anglais) {
		return DatesCv.periode(sansEspacesAuxBords(debut), sansEspacesAuxBords(fin), enCours, ouverte, anglais);
	}

	/** Lignes de coordonnées : les coordonnées, puis les liens sur leur propre ligne, pour que la coupure ne dépende pas de la largeur. */
	private static List<List<Contact>> contact(ContenuCv.Identite identite) {
		List<Contact> ville = texte(identite.localite());
		List<Contact> email = texte(identite.email());
		List<Contact> telephone = texte(telephone(identite.telephone()));
		List<Contact> liens = identite.liens().stream().map(CvHtml::lien).filter(Objects::nonNull).toList();
		return Stream.of(ensemble(ville, email, telephone), liens).filter(ligne -> !ligne.isEmpty()).toList();
	}

	/** Lien de l'en-tête : son libellé, sinon son adresse courte. Aucun si l'adresse n'est pas une adresse web. */
	private static Contact lien(ContenuCv.Lien lien) {
		String url = adresseWeb(lien.url());
		if (url == null) {
			return null;
		}
		return new Contact(renseigne(lien.libelle()) ? sansEspacesAuxBords(lien.libelle()) : adresseCourte(url), url);
	}

	/**
	 * « https://www.linkedin.com/in/x/ » → « linkedin.com/in/x » : l'adresse qu'on lit sur un CV imprimé, et qu'un ATS,
	 * qui ne garde que le texte visible, peut reconnaître. Le lien, lui, garde l'adresse complète.
	 */
	static String adresseCourte(String url) {
		return HORS_ADRESSE_COURTE.matcher(url).replaceAll("");
	}

	private static List<Contact> texte(String texte) {
		return renseigne(texte) ? List.of(new Contact(texte, null)) : List.of();
	}

	@SafeVarargs
	private static List<Contact> ensemble(List<Contact>... morceaux) {
		return Stream.of(morceaux).flatMap(List::stream).toList();
	}

	/** « 0782967747 » → « 07 82 96 77 47 », « +33782967747 » → « +33 7 82 96 77 47 ». Un autre numéro reste tel quel. */
	static String telephone(String numero) {
		String texte = sansEspacesAuxBords(numero);
		Matcher morceaux = TELEPHONE_FRANCAIS.matcher(SEPARATEURS_TELEPHONE.matcher(texte).replaceAll(""));
		if (!morceaux.matches()) {
			return texte;
		}
		String debut = morceaux.group(1).equals("0") ? "0" + morceaux.group(2) : "+33 " + morceaux.group(2);
		return String.join(" ", debut, morceaux.group(3), morceaux.group(4), morceaux.group(5), morceaux.group(6));
	}

	private static String complements(ContenuCv contenu, boolean anglais, String separateur) {
		ContenuCv.Identite identite = contenu.identite();
		List<String> permis = identite.permis();
		String conduite = permis.isEmpty() ? "" : (anglais ? "Driving licence " : "Permis ") + String.join(", ", permis);
		ContenuCv.Disponibilite disponibilite = contenu.disponibilite();
		String disponible = "";
		if (disponibilite.immediate()) {
			disponible = anglais ? "Available immediately" : "Disponible immédiatement";
		} else if (renseigne(disponibilite.date())) {
			disponible = (anglais ? "Available from " : "Disponible à partir du ")
					+ DatesCv.formaterJour(disponibilite.date(), anglais);
		}
		String mobilite = sansEspacesAuxBords(identite.mobilite());
		String deplacement = mobilite.isEmpty() ? "" : (anglais ? "Mobility: " : "Mobilité : ") + mobilite;
		return Stream.of(conduite, disponible, deplacement).filter(CvHtml::renseigne).collect(joining(separateur));
	}

	private static String adresseWeb(String valeur) {
		String adresse = sansEspacesAuxBords(valeur);
		boolean http = HTTP.matcher(adresse).find();
		if (adresse.isEmpty() || (!http && SCHEMA.matcher(adresse).find())) {
			return null;
		}
		String url = http ? adresse : "https://" + adresse;
		try {
			URI uri = URI.create(url);
			return uri.getRawAuthority() == null || uri.getPort() > 65535 ? null : url;
		} catch (IllegalArgumentException erreur) {
			return null;
		}
	}

	private static String siRenseigne(String texte) {
		return renseigne(texte) ? texte : null;
	}

	private static boolean renseigne(String texte) {
		return !sansEspacesAuxBords(texte).isEmpty();
	}

	record Contact(String texte, String url) {
	}

	record Experience(String poste, String entreprise, String lieu, String periode, String description,
			List<String> realisations) {
	}

	record Formation(String diplome, String etablissement, String lieu, String mention, String periode, String description,
			List<Point> points) {
	}

	/** Point clé d'une formation : son thème, s'il en a un (en gras), puis son contenu. */
	record Point(String theme, String texte) {
	}

	record Projet(String titre, String url, String periode, String description) {
	}

	record Certification(String nom, String organisme, String date, String url) {
	}

	record Groupe(String nom, String elements) {
	}
}
