package fr.miage.suivicandidatures.lettres;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import fr.miage.suivicandidatures.analyses.AnalysePourLettre;
import fr.miage.suivicandidatures.analyses.AnalysePourLettre.Source;
import fr.miage.suivicandidatures.candidatures.Candidature;
import fr.miage.suivicandidatures.cv.CouleurCv;
import fr.miage.suivicandidatures.cv.CvPourLettre;
import fr.miage.suivicandidatures.cv.CvPourLettre.Entete;
import fr.miage.suivicandidatures.cv.InterligneCv;
import fr.miage.suivicandidatures.cv.MoteurPdf;
import fr.miage.suivicandidatures.cv.PoliceCv;
import fr.miage.suivicandidatures.cv.TailleCv;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * PDF de la lettre : la même feuille que l'éditeur (lettre-modele.css), les mêmes polices que le CV.
 * En-tête et mise en forme par défaut : le CV de l'analyse dont la lettre est partie, sinon la dernière analyse.
 */
@Component
class LettrePdf {

	private static final DateTimeFormatter JOUR_FR = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);
	private static final DateTimeFormatter JOUR_EN = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

	private final SpringTemplateEngine gabarits;
	private final MoteurPdf moteur;
	private final CvPourLettre cvs;
	private final AnalysePourLettre analyses;
	private final String css;

	LettrePdf(SpringTemplateEngine gabarits, MoteurPdf moteur, CvPourLettre cvs, AnalysePourLettre analyses)
			throws IOException {
		this.gabarits = gabarits;
		this.moteur = moteur;
		this.cvs = cvs;
		this.analyses = analyses;
		css = new ClassPathResource("static/lettre-modele.css").getContentAsString(StandardCharsets.UTF_8);
	}

	record Fichier(String nom, byte[] contenu) {
	}

	Fichier generer(Candidature c, LettreMotivation lettre, LocalDate jour) {
		Rendu rendu = rendu(c, lettre, jour, true);
		String nom = "Lettre-" + MoteurPdf.nomDeFichier(rendu.entete().nom(), "Candidat") + "-"
				+ MoteurPdf.nomDeFichier(c.getEntreprise(), "Entreprise") + ".pdf";
		return new Fichier(nom, moteur.generer(rendu.html(), rendu.police()));
	}

	/** La même feuille que le PDF, en HTML pour l'écran (vignettes de « Mes lettres ») : la page A4 garde ses marges. */
	String apercu(Candidature c, LettreMotivation lettre, LocalDate jour) {
		return rendu(c, lettre, jour, false).html();
	}

	private record Rendu(String html, Entete entete, PoliceCv police) {
	}

	private Rendu rendu(Candidature c, LettreMotivation lettre, LocalDate jour, boolean pourPdf) {
		Long candidat = c.getUtilisateurId();
		Optional<Source> source = analyses.parId(candidat, lettre.getAnalyseId())
				.or(() -> analyses.derniere(candidat, c.getOffreId(), c.getIntitule(), c.getEntreprise()));
		Entete entete = cvs.entete(candidat, source.map(Source::cvId).orElse(null),
				source.map(Source::cvContenu).orElse(null));
		boolean anglais = source.map(s -> "EN".equals(s.langue())).orElse(false);
		MiseEnForme propre = lettre.miseEnForme();
		PoliceCv police = Objects.requireNonNullElse(propre.police(), entete.police());
		String html = rendre(c, lettre.contenu(), entete, anglais, police,
				Objects.requireNonNullElse(propre.couleur(), entete.couleur()),
				Objects.requireNonNullElse(propre.taille(), entete.taille()),
				Objects.requireNonNullElse(propre.interligne(), entete.interligne()), jour, pourPdf);
		return new Rendu(html, entete, police);
	}

	String rendre(Candidature c, ContenuLettre contenu, Entete entete, boolean anglais, PoliceCv police,
			CouleurCv couleur, TailleCv taille, InterligneCv interligne, LocalDate jour, boolean pourPdf) {
		Context contexte = new Context(anglais ? Locale.ENGLISH : Locale.FRENCH);
		contexte.setVariable("pdf", pourPdf);
		contexte.setVariable("langue", anglais ? "en" : "fr");
		contexte.setVariable("titre", (anglais ? "Cover letter – " : "Lettre de motivation – ") + c.getEntreprise());
		contexte.setVariable("css", css);
		String classe = "lettre-feuille"
				+ (taille == TailleCv.NORMALE ? "" : " taille-" + taille.name().toLowerCase(Locale.ROOT))
				+ (interligne == InterligneCv.NORMAL ? "" : " interligne-" + interligne.name().toLowerCase(Locale.ROOT));
		contexte.setVariable("classe", classe);
		contexte.setVariable("style", "--l-police: %s; --l-titres: %s; --l-texte: %s;"
				.formatted(police.familleCss(), couleur.titres(), couleur.texte()));
		contexte.setVariable("nom", entete.nom());
		contexte.setVariable("coordonnees", entete.coordonnees());
		contexte.setVariable("destinataire", Stream.of(c.getEntreprise(), c.getLieu())
				.filter(ligne -> ligne != null && !ligne.isBlank()).map(String::strip).toList());
		contexte.setVariable("date", date(entete.ville(), jour, anglais));
		contexte.setVariable("libelleObjet", anglais ? "Subject:" : "Objet :");
		contexte.setVariable("objet", contenu.objet());
		contexte.setVariable("appel", anglais ? "Dear Hiring Manager," : "Madame, Monsieur,");
		contexte.setVariable("parties", Stream.of(contenu.accroche(), contenu.corps(), contenu.conclusion(),
				contenu.politesse()).filter(texte -> !texte.isBlank()).toList());
		return gabarits.process("lettre/lettre", contexte);
	}

	/** « Lyon, le 30 novembre 2026 » ; « Lyon, 30 November 2026 » en anglais. Même règle que l'éditeur. */
	static String date(String villeCv, LocalDate jour, boolean anglais) {
		String ville = villeCv == null ? "" : villeCv.split("[,(]", 2)[0].strip();
		if (anglais) {
			return ville.isEmpty() ? jour.format(JOUR_EN) : ville + ", " + jour.format(JOUR_EN);
		}
		return (ville.isEmpty() ? "Le " : ville + ", le ") + jour.format(JOUR_FR);
	}
}
