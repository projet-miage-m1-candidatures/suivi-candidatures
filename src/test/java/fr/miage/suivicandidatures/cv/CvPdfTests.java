package fr.miage.suivicandidatures.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class CvPdfTests {

	private final CvHtml html = new CvHtml(moteur());
	private final CvPdf pdf = new CvPdf(html, new MoteurPdf(), mock(PhotoCvRepository.class));

	CvPdfTests() throws IOException {
	}

	@ParameterizedTest
	@MethodSource("modelesEtPolices")
	void genereUnPdfA4AvecDuTexteEtLesPolicesIntegrees(ModeleCv modele, PoliceCv police) throws IOException {
		Cv cv = cv(modele, police, LangueCv.FR, "Profil de test", List.of(experience(0)), List.of());
		assertThat(html.rendre(cv)).contains("<article class=\"cv " + modele.classesCss() + "\"");
		byte[] resultat = pdf.generer(cv);
		assertThat(resultat).startsWith("%PDF".getBytes(StandardCharsets.US_ASCII));
		try (PDDocument document = Loader.loadPDF(resultat)) {
			assertThat(document.getNumberOfPages()).isEqualTo(1);
			PDPage page = document.getPage(0);
			assertThat(page.getMediaBox().getWidth()).isCloseTo(595.28f, within(0.5f));
			assertThat(page.getMediaBox().getHeight()).isCloseTo(841.89f, within(0.5f));
			String texte = new PDFTextStripper().getText(document);
			assertThat(titres(texte)).contains("ÉLODIEDUPONT");
			assertThat(texte).contains("Profil de test");
			List<String> fontes = new ArrayList<>();
			for (var cle : page.getResources().getFontNames()) {
				PDFont fonte = page.getResources().getFont(cle);
				assertThat(fonte.isEmbedded()).as(fonte.getName()).isTrue();
				fontes.add(fonte.getName().replaceFirst("^[A-Z]{6}\\+", ""));
			}
			String famille = police.famille().replace(" ", "");
			String regular = police == PoliceCv.IBM_PLEX_SANS ? famille : famille + "-Regular";
			assertThat(fontes).contains(regular, famille + "-Bold");
		}
	}

	@Test
	void echappeLesBalisesSaisiesEtImprimeLeurTexte() throws IOException {
		String profil = "<script>alert('test')</script> & du texte";
		Cv cv = cv(ModeleCv.SOULIGNE, PoliceCv.INTER, LangueCv.EN, profil, List.of(), List.of());
		assertThat(html.rendre(cv)).contains("&lt;script&gt;", "&lt;/script&gt;", "&amp; du texte", "<h2><span>Profile</span></h2>")
				.doesNotContain("<script>");
		try (PDDocument document = Loader.loadPDF(pdf.generer(cv))) {
			assertThat(new PDFTextStripper().getText(document)).contains("Profile", profil);
		}
	}

	@Test
	void restitueToutesLesSectionsDansLOrdreAvecLesBonsLiens() throws IOException {
		Cv cv = cvComplet(LangueCv.FR);
		String gabarit = html.rendre(cv);
		List<String> rubriques = List.of("Profil", "Compétences", "Expériences", "Projets", "Formation",
				"Certifications", "Langues et centres d’intérêt");
		assertThat(rubriques(gabarit)).containsExactlyElementsOf(rubriques);
		assertThat(gabarit).contains("<p class=\"cv-description\">Maintenance de la plateforme.</p>",
				"<li>Déployé le pipeline.</li>", "href=\"https://github.com/elodie\"", ">GitHub</a>",
				"href=\"https://example.test/projet\"", ">Entrepôt de données</a>",
				">Entrepôt de données</a></strong><span class=\"cv-date\">mai 2025 – juin 2025</span></p>",
				"href=\"http://example.test/badge\"", ">Certificat SQL</a>")
				.doesNotContain("javascript:", ">https://example.test/projet<", ">http://example.test/badge<");
		assertThat(gabarit.indexOf("Maintenance de la plateforme.")).isLessThan(gabarit.indexOf("Déployé le pipeline."));
		try (PDDocument document = Loader.loadPDF(pdf.generer(cv))) {
			String texte = new PDFTextStripper().getText(document);
			assertThat(texte.lines().map(String::strip).filter(rubriques::contains)).containsExactlyElementsOf(rubriques);
			assertThat(texte).contains("Élodie Dupont", "Permis B, BE", "Disponible à partir du 1er décembre 2026",
					"Savoir-être", "Rigueur", "Mention Bien", "Randonnée", "GitHub", "Titre sans lien")
					.doesNotContain("javascript:", "example.test/projet", "example.test/badge");
			List<String> liens = new ArrayList<>();
			for (PDPage page : document.getPages()) {
				for (var annotation : page.getAnnotations()) {
					if (annotation instanceof PDAnnotationLink lien && lien.getAction() instanceof PDActionURI cible) {
						liens.add(cible.getURI());
					}
				}
			}
			assertThat(liens).containsExactlyInAnyOrder("https://linkedin.com/in/elodie", "https://github.com/elodie", "https://example.test/projet",
					"http://example.test/badge");
		}
	}

	@Test
	void metExperiencesEtFormationsSurDeuxLignesDansLeClassique() throws IOException {
		Cv cv = avecReglages(cvComplet(LangueCv.FR), ModeleCv.CLASSIQUE, null, null);
		String gabarit = html.rendre(cv);
		assertThat(gabarit).contains("<span class=\"cv-coordonnee\">Paris</span><span> • </span><span class=\"cv-coordonnee\">elodie@example.test</span>",
				"<p><strong>Stage</strong><span class=\"cv-date\">avr. 2026 – aujourd’hui</span></p>",
				"<p class=\"cv-ligne2\">Nordlys<span class=\"cv-lieu\">Paris</span></p>",
				"<p><strong>Master MIAGE</strong> • Mention Bien<span class=\"cv-date\">2024 – 2026</span></p>",
				"<p class=\"cv-ligne2\">Paris Nanterre<span class=\"cv-lieu\">Nanterre</span></p>",
				"Permis B, BE • Disponible à partir du 1er décembre 2026",
				"<div class=\"cv-item cv-item-ligne\">",
				"<h2><span>Langues et centres d’intérêt</span></h2>",
				"<p><strong>Langues :</strong> Anglais (C1)</p>", "<p><strong>Centres d’intérêt :</strong> Randonnée</p>")
				.doesNotContain(" · ", "<h2><span>Langues</span></h2>", "<h2><span>Centres d’intérêt</span></h2>");
		assertThat(rubriques(gabarit)).endsWith("Certifications", "Langues et centres d’intérêt");
		try (PDDocument document = Loader.loadPDF(pdf.generer(cv))) {
			String texte = new PDFTextStripper().getText(document);
			assertThat(texte).contains("Nordlys", "Paris Nanterre", "Nanterre", "Mention Bien")
					.as("liens lus à leur place, dans l'ordre du fichier, sur leur propre ligne")
					.contains("Paris • elodie@example.test • 06 00 00 00 00" + System.lineSeparator() + "LinkedIn • GitHub");
			assertThat(document.getNumberOfPages()).isEqualTo(1);
		}
	}

	// Les variantes reprennent tout le Classique : seules les classes de l'article (le style des titres) changent.
	@ParameterizedTest
	@EnumSource(ModeleCv.class)
	void neChangeQueLeStyleDesTitresSelonLeModele(ModeleCv modele) throws IOException {
		Cv cv = avecReglages(cvComplet(LangueCv.FR), modele, CouleurCv.BLEU, null);
		String classique = html.rendre(avecReglages(cvComplet(LangueCv.FR), ModeleCv.CLASSIQUE, CouleurCv.BLEU, null));
		assertThat(html.rendre(cv)).isEqualTo(classique.replace("class=\"cv modele-classique\"", "class=\"cv " + modele.classesCss() + "\""));
		try (PDDocument document = Loader.loadPDF(pdf.generer(cv))) {
			assertThat(new PDFTextStripper().getText(document)).contains("Paris • elodie@example.test • 06 00 00 00 00");
			assertThat(document.getNumberOfPages()).isEqualTo(1);
		}
	}

	// Un ATS lit souvent le texte dans l'ordre du fichier : une date flottante y partirait en tête de page, loin de son intitulé.
	@Test
	void litChaqueDateJusteApresSonIntituleDansLeHarvard() throws IOException {
		try (PDDocument document = Loader.loadPDF(pdf.generer(avecReglages(cvComplet(LangueCv.FR), ModeleCv.CLASSIQUE, null, null)))) {
			String texte = new PDFTextStripper().getText(document).replaceAll("\\s+", " ");
			assertThat(texte).contains("Stage avr. 2026 – aujourd’hui Nordlys Paris Maintenance",
					"Master MIAGE • Mention Bien 2024 – 2026 Paris Nanterre Nanterre Parcours",
					"Entrepôt de données mai 2025 – juin 2025 Prototype", "Certificat SQL • Organisme mai 2026");
		}
	}

	// Comme un groupe de compétences : une ligne sans puce, le thème en gras ; un ATS lit le thème juste avant son
	// contenu, dans chaque modèle. Une ligne sans contenu n'est pas affichée.
	@ParameterizedTest
	@EnumSource(ModeleCv.class)
	void afficheLesPointsClesDUneFormationSansPuceAvecLeThemeEnGras(ModeleCv modele) throws IOException {
		Cv cv = avecReglages(cvComplet(LangueCv.FR), modele, null, null);
		assertThat(html.rendre(cv)).contains("<p><strong>Spécialisation :</strong> Ingénierie des données</p>",
				"<p>Mémoire sur la qualité des données, noté 17/20</p>").doesNotContain("Thème sans contenu");
		try (PDDocument document = Loader.loadPDF(pdf.generer(cv))) {
			assertThat(new PDFTextStripper().getText(document).replaceAll("\\s+", " "))
					.contains("Parcours données. Spécialisation : Ingénierie des données Mémoire sur la qualité des données, noté 17/20");
		}
	}

	// L'ordre des sections est un réglage du CV ; le profil reste en tête. « Langues et centres d'intérêt » prend la place
	// des langues.
	@Test
	void afficheLesSectionsDansLOrdreDuCv() throws IOException {
		List<String> ordre = List.of("langues", "formations", "experiences");
		assertThat(rubriques(html.rendre(avecOrdre(ModeleCv.CLASSIQUE, ordre)))).containsExactly("Profil",
				"Langues et centres d’intérêt", "Formation", "Expériences", "Compétences", "Projets", "Certifications");
		try (PDDocument document = Loader.loadPDF(pdf.generer(avecOrdre(ModeleCv.CLASSIQUE, ordre)))) {
			assertThat(new PDFTextStripper().getText(document)).containsSubsequence("Profil", "Langues et centres d’intérêt",
					"Formation", "Expériences", "Compétences");
		}
	}

	// Un titre choisi remplace celui de la langue du CV ; vide, il le laisse. Le titre du regroupement
	// « Langues et centres d'intérêt » se choisit à part.
	@Test
	void afficheLesTitresChoisisDesSections() throws IOException {
		Map<String, String> titres = Map.of("experiences", " Expérience professionnelle ", "projets", " ",
				"languesEtInterets", "Langues & loisirs", "competences", "Stack technique");
		assertThat(rubriques(html.rendre(avecTitres(cvComplet(LangueCv.EN), ModeleCv.CLASSIQUE, titres)))).containsExactly(
				"Profile", "Stack technique", "Expérience professionnelle", "Projects", "Education", "Certifications",
				"Langues &amp; loisirs");
		try (PDDocument document = Loader.loadPDF(pdf.generer(avecTitres(cvComplet(LangueCv.FR), ModeleCv.CLASSIQUE, titres)))) {
			assertThat(new PDFTextStripper().getText(document)).containsSubsequence("Stack technique",
					"Expérience professionnelle", "Projets", "Langues & loisirs");
		}
	}

	private static Cv avecTitres(Cv cv, ModeleCv modele, Map<String, String> titres) {
		ContenuCv c = cv.getContenu();
		ContenuCv contenu = new ContenuCv(c.identite(), c.profil(), c.competences(), c.savoirEtre(), c.centresInteret(),
				c.experiences(), c.formations(), c.projets(), c.langues(), c.certifications(), c.disponibilite(), titres);
		return new Cv(1L, new DemandeCv(cv.getTitre(), cv.getLangue(), modele, null, null, null, null, contenu), Instant.EPOCH);
	}

	private static Cv avecOrdre(ModeleCv modele, List<String> ordre) {
		Cv cv = cvComplet(LangueCv.FR);
		return new Cv(1L, new DemandeCv(cv.getTitre(), cv.getLangue(), modele, null, null, null, null, cv.getContenu(), null,
				ordre), Instant.EPOCH);
	}

	@Test
	void appliqueLaCouleurEtLaTailleDansLePdf() throws IOException {
		Cv cv = cvComplet(LangueCv.FR);
		Cv petit = avecReglages(cv, ModeleCv.SOULIGNE, CouleurCv.ANTHRACITE, new TailleCv(9));
		Cv grand = avecReglages(cv, ModeleCv.SOULIGNE, CouleurCv.ANTHRACITE, new TailleCv(12));
		assertThat(html.rendre(grand)).contains("class=\"cv modele-classique filet-dessous\"",
				"font-size: 12pt; --cv-police:", "--cv-titres: #2b2f36; --cv-texte: #4a4f57;");
		try (PDDocument petitPdf = Loader.loadPDF(pdf.generer(petit));
				PDDocument grandPdf = Loader.loadPDF(pdf.generer(grand))) {
			assertThat(tailleMaximale(grandPdf)).isGreaterThan(tailleMaximale(petitPdf));
			BufferedImage image = new PDFRenderer(grandPdf).renderImageWithDPI(0, 144);
			assertThat(contientCouleur(image, "#2b2f36")).isTrue();
			assertThat(contientCouleur(image, "#4a4f57")).isTrue();
		}
	}

	@ParameterizedTest
	@CsvSource({"SERRE, 'cv modele-classique filet-ligne interligne-serre'",
			"AERE, 'cv modele-classique filet-ligne interligne-aere'",
			"NORMAL, 'cv modele-classique filet-ligne'"})
	void appliqueLInterligneSurLeCvDansLeHtmlDuPdf(InterligneCv interligne, String classe) {
		ContenuCv contenu = cvComplet(LangueCv.FR).getContenu();
		DemandeCv demande = new DemandeCv("CV de test", LangueCv.FR, ModeleCv.PROLONGE, null, null,
				new TailleCv(9.5), interligne, contenu);
		Cv cv = new Cv(1L, demande, Instant.EPOCH);

		assertThat(html.rendre(cv)).contains("<article class=\"" + classe + "\"");
	}

	@Test
	void metLEnTeteEnDeuxPartiesSansChangerLOrdreDeLecture() throws IOException {
		Cv centre = cvComplet(LangueCv.FR);
		Cv deuxParties = new Cv(1L, new DemandeCv(centre.getTitre(), centre.getLangue(), centre.getModele(),
				centre.getPolice(), centre.getCouleur(), centre.getTaille(), centre.getInterligne(), centre.getContenu(),
				null, null, EnteteCv.DEUX_PARTIES), Instant.EPOCH);

		assertThat(html.rendre(centre)).contains("<article class=\"cv modele-classique\"");
		assertThat(html.rendre(deuxParties)).contains("<article class=\"cv modele-classique entete-deux-parties\"");
		// Côte à côte, le nom et les coordonnées prennent moins de hauteur : le profil remonte.
		assertThat(positionTitre(pdf, centre, "Profil") - positionTitre(pdf, deuxParties, "Profil"))
				.as("remontée du profil en points PDF").isGreaterThan(15f);
		// Un ATS lit toujours le nom, le poste, puis les lignes de coordonnées, chacune entière.
		try (PDDocument document = Loader.loadPDF(pdf.generer(deuxParties))) {
			assertThat(new PDFTextStripper().getText(document)).startsWith(String.join("\n", "Élodie Dupont", "Data engineer",
					"Paris • elodie@example.test • 06 00 00 00 00", "LinkedIn • GitHub", "Permis B, BE • Disponible à partir du 1er décembre 2026"));
		}
	}

	@ParameterizedTest
	@EnumSource(value = EnteteCv.class, names = {"PHOTO_GAUCHE", "PHOTO_DROITE"})
	void metLaPhotoACoteDeLEnTeteSansChangerLOrdreDeLecture(EnteteCv entete) throws IOException {
		Cv cv = avecEntete(cvComplet(LangueCv.FR), entete);
		cv.photoChangee(true, Instant.EPOCH);
		byte[] photo = jpegRouge();
		PhotoCvRepository photos = mock(PhotoCvRepository.class);
		when(photos.findById(any())).thenReturn(Optional.of(new PhotoCv(1L, photo)));
		String cote = entete == EnteteCv.PHOTO_GAUCHE ? "gauche" : "droite";

		assertThat(html.rendre(cv, photo)).contains("<article class=\"cv modele-classique entete-photo photo-" + cote + "\"",
				"<img class=\"cv-photo\" src=\"data:image/jpeg;base64,");
		try (PDDocument document = Loader.loadPDF(new CvPdf(html, new MoteurPdf(), photos).generer(cv))) {
			// L'image n'a pas de texte : un ATS lit l'en-tête comme sans photo.
			assertThat(new PDFTextStripper().getText(document)).startsWith(String.join("\n", "Élodie Dupont", "Data engineer",
					"Paris • elodie@example.test • 06 00 00 00 00", "LinkedIn • GitHub", "Permis B, BE • Disponible à partir du 1er décembre 2026"));
			// La photo (rouge) est en haut de la page, du côté choisi.
			BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 72);
			List<Integer> rouges = IntStream.range(0, page.getWidth()).filter(x -> IntStream.range(0, 150)
					.anyMatch(y -> estRouge(page.getRGB(x, y)))).boxed().toList();
			assertThat(rouges).isNotEmpty();
			if (entete == EnteteCv.PHOTO_GAUCHE) {
				assertThat(rouges.getLast()).isLessThan(page.getWidth() / 4);
			} else {
				assertThat(rouges.getFirst()).isGreaterThan(page.getWidth() * 3 / 4);
			}
		}
	}

	@Test
	void laisseLEnTeteAligneAGaucheSansPhoto() {
		Cv cv = avecEntete(cvComplet(LangueCv.FR), EnteteCv.PHOTO_DROITE);
		PhotoCvRepository photos = mock(PhotoCvRepository.class);

		assertThat(html.rendre(cv)).contains("<article class=\"cv modele-classique entete-photo photo-droite\"")
				.doesNotContain("<img");
		new CvPdf(html, new MoteurPdf(), photos).generer(cv);
		verifyNoInteractions(photos);
	}

	private static Cv avecEntete(Cv cv, EnteteCv entete) {
		return new Cv(1L, new DemandeCv(cv.getTitre(), cv.getLangue(), cv.getModele(), cv.getPolice(), cv.getCouleur(),
				cv.getTaille(), cv.getInterligne(), cv.getContenu(), null, null, entete), Instant.EPOCH);
	}

	private static byte[] jpegRouge() throws IOException {
		BufferedImage image = new BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB);
		Graphics2D dessin = image.createGraphics();
		dessin.setColor(Color.RED);
		dessin.fillRect(0, 0, 400, 400);
		dessin.dispose();
		ByteArrayOutputStream sortie = new ByteArrayOutputStream();
		ImageIO.write(image, "jpg", sortie);
		return sortie.toByteArray();
	}

	private static boolean estRouge(int rgb) {
		Color couleur = new Color(rgb);
		return couleur.getRed() > 200 && couleur.getGreen() < 60 && couleur.getBlue() < 60;
	}

	@Test
	void resserreLesEspacementsEntreLesSectionsDansLePdf() throws IOException {
		Cv normal = cvComplet(LangueCv.FR);
		Cv serre = new Cv(1L, new DemandeCv(normal.getTitre(), normal.getLangue(), normal.getModele(),
				normal.getPolice(), normal.getCouleur(), normal.getTaille(), InterligneCv.SERRE, normal.getContenu()),
				Instant.EPOCH);
		String titre = "Certifications";

		assertThat(positionTitre(pdf, normal, titre) - positionTitre(pdf, serre, titre))
				.as("remontée de Certifications en points PDF").isGreaterThan(20f);

		// Une hauteur de ligne identique permet de mesurer uniquement l'effet des espacements.
		CvPdf pdfHauteurFixe = new CvPdf(new CvHtml(moteur()) {
			@Override
			String rendre(Cv cv, byte[] photo) {
				return super.rendre(cv, photo).replace("</head>", """
						<style type="text/css">.cv, .cv.interligne-serre { line-height: 1.35; }</style>
						</head>
						""");
			}
		}, new MoteurPdf(), mock(PhotoCvRepository.class));
		assertThat(positionTitre(pdfHauteurFixe, normal, titre) - positionTitre(pdfHauteurFixe, serre, titre))
				.as("remontée due aux espacements seuls, en points PDF").isGreaterThan(20f);
	}

	@ParameterizedTest
	@EnumSource(LangueCv.class)
	void ajouteLaMobiliteApresLePermisEtLaDisponibilite(LangueCv langue) throws IOException {
		String complements = langue == LangueCv.FR ? "Permis B, BE • Disponible à partir du 1er décembre 2026"
				: "Driving licence B, BE • Available from December 1, 2026";
		String libelle = langue == LangueCv.FR ? "Mobilité : " : "Mobility: ";
		Cv avec = cvComplet(langue, "\u00a0Île-de-France & télétravail ");
		String debutLigne = "<p class=\"cv-contact\">";
		assertThat(html.rendre(avec)).contains(debutLigne + complements + " • " + libelle
				+ "Île-de-France &amp; télétravail</p>");
		try (PDDocument document = Loader.loadPDF(pdf.generer(avec))) {
			assertThat(new PDFTextStripper().getText(document)).contains(complements + " • " + libelle
					+ "Île-de-France & télétravail");
		}

		Cv sans = cvComplet(langue);
		String gabarit = html.rendre(sans);
		assertThat(gabarit).contains(debutLigne + complements + "</p>");
		assertThat(html.rendre(cvComplet(langue, "\t\u00a0 "))).isEqualTo(gabarit);
		try (PDDocument document = Loader.loadPDF(pdf.generer(sans))) {
			assertThat(new PDFTextStripper().getText(document)).contains(complements).doesNotContain(libelle);
		}
	}

	@ParameterizedTest
	@EnumSource(LangueCv.class)
	void afficheUneExperienceSansFinCommeEnCours(LangueCv langue) throws IOException {
		try (PDDocument document = Loader.loadPDF(pdf.generer(cvComplet(langue)))) {
			String texte = new PDFTextStripper().getText(document);
			assertThat(texte).contains(langue == LangueCv.FR ? "avr. 2026 – aujourd’hui" : "Apr 2026 – Present");
			assertThat(texte).contains(langue == LangueCv.FR
					? "Disponible à partir du 1er décembre 2026" : "Available from December 1, 2026");
		}
	}

	@ParameterizedTest
	@EnumSource(ModeleCv.class)
	void gardeLesElementsEtLesTitresDeSectionEnsemble(ModeleCv modele) throws IOException {
		List<ContenuCv.Experience> experiences = IntStream.range(0, 18).mapToObj(CvPdfTests::experience).toList();
		List<ContenuCv.Formation> formations = IntStream.range(0, 12)
				.mapToObj(i -> new ContenuCv.Formation("Diplome-" + i + "-DEBUT",
						"Université de test, établissement de formation ".repeat(2) + "Diplome-" + i + "-FIN",
						"", "", "2024", "2026", false, "", List.of()))
				.toList();
		Cv cv = cv(modele, modele.policeParDefaut(), LangueCv.EN, "Profil de test", experiences, formations);
		List<String> pages = pagesPdf(cv);
		assertThat(pages).hasSizeGreaterThan(1);
		for (int i = 0; i < experiences.size(); i++) {
			String tag = "Poste-" + i + "-";
			assertThat(pageAvec(pages, tag + "DEBUT")).contains(tag + "FIN");
		}
		for (int i = 0; i < formations.size(); i++) {
			String tag = "Diplome-" + i + "-";
			assertThat(pageAvec(pages, tag + "DEBUT")).contains(tag + "FIN");
		}
		assertThat(titres(pageAvec(pages, "Profil de test"))).contains("PROFILE");
		assertThat(titres(pageAvec(pages, "Poste-0-DEBUT"))).contains("EXPERIENCE");
		assertThat(titres(pageAvec(pages, "Diplome-0-DEBUT"))).contains("EDUCATION");
	}

	// La dernière expérience s'allonge ligne par ligne : la formation finit par passer la fin de la page, et une des
	// longueurs ne laisse en bas de page que la place du titre. Le titre doit toujours suivre son diplôme.
	@Test
	void deplaceLeTitreDeFormationQuandIlNeRestePasAssezDePlacePourLeDiplome() throws IOException {
		boolean deuxPages = false;
		for (int lignes = 1; lignes <= 8; lignes++) {
			int derniere = lignes;
			List<ContenuCv.Experience> experiences = IntStream.rangeClosed(1, 8)
					.mapToObj(i -> new ContenuCv.Experience("Mission " + i, "Nordlys", "Paris", "2025-04", "", true, "",
							IntStream.range(0, i == 8 ? derniere : 4).mapToObj(n -> "Réalisation " + n
									+ ". Développement et simplification d’un traitement de données dans l’entrepôt partagé.")
									.toList())).toList();
			Cv cv = cv(ModeleCv.CLASSIQUE, PoliceCv.SOURCE_SERIF_4, LangueCv.EN,
					"Je conçois des chaînes de traitement de données fiables et je documente leur fonctionnement.",
					experiences, List.of(new ContenuCv.Formation("Master MIAGE", "Université Paris Nanterre", "", "", "2025", "",
							true, "", List.of())));

			List<String> pages = pagesPdf(cv);
			assertThat(titres(pageAvec(pages, "Master MIAGE"))).as("%d lignes", lignes).contains("EDUCATION");
			deuxPages |= pages.size() == 2;
		}
		assertThat(deuxPages).as("la formation a fini par passer sur la deuxième page").isTrue();
	}

	@Test
	void conserveToutLeTexteDuneExperiencePlusHauteQuunePage() throws IOException {
		List<String> realisations = IntStream.range(0, 25)
				.mapToObj(i -> "Repere" + i + "DEBUT " + "Réalisation documentée avec plusieurs résultats. ".repeat(8)
						+ "Repere" + i + "FIN")
				.toList();
		ContenuCv.Experience experience = new ContenuCv.Experience("Projet long", "Équipe", "Paris", "", "", false, "", realisations);
		List<String> pages = pagesPdf(cv(ModeleCv.SOULIGNE, PoliceCv.INTER, LangueCv.EN, "Profil de test",
				List.of(experience), List.of()));
		assertThat(pages).hasSizeGreaterThan(1);
		assertThat(pageAvec(pages, "Projet long")).contains("Experience", "Repere0DEBUT");
		String document = String.join("\n", pages);
		for (int i = 0; i < realisations.size(); i++) {
			assertThat(document).containsOnlyOnce("Repere" + i + "DEBUT").containsOnlyOnce("Repere" + i + "FIN");
		}
	}

	private List<String> pagesPdf(Cv cv) throws IOException {
		try (PDDocument document = Loader.loadPDF(pdf.generer(cv))) {
			List<String> pages = new ArrayList<>();
			PDFTextStripper lecteur = new PDFTextStripper();
			for (int page = 1; page <= document.getNumberOfPages(); page++) {
				lecteur.setStartPage(page);
				lecteur.setEndPage(page);
				pages.add(lecteur.getText(document));
			}
			return pages;
		}
	}

	private static String pageAvec(List<String> pages, String texte) {
		return pages.stream().filter(page -> page.contains(texte)).findFirst().orElseThrow(
				() -> new AssertionError("Texte absent du PDF : " + texte));
	}

	private static String titres(String page) {
		return page.toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
	}

	private static List<String> rubriques(String gabarit) {
		return Pattern.compile("<h2><span>([^<]+)</span></h2>").matcher(gabarit).results()
				.map(resultat -> resultat.group(1)).toList();
	}

	private static float positionTitre(CvPdf moteurPdf, Cv cv, String titre) throws IOException {
		try (PDDocument document = Loader.loadPDF(moteurPdf.generer(cv))) {
			assertThat(document.getNumberOfPages()).isEqualTo(1);
			List<Float> positions = new ArrayList<>();
			PDFTextStripper lecteur = new PDFTextStripper() {
				@Override
				protected void writeString(String texte, List<TextPosition> caracteres) {
					if (titres(texte).equals(titres(titre))) {
						positions.add(caracteres.getFirst().getYDirAdj());
					}
				}
			};
			lecteur.getText(document);
			assertThat(positions).as("position du titre %s sur la page", titre).hasSize(1);
			return positions.getFirst();
		}
	}

	private static float tailleMaximale(PDDocument document) throws IOException {
		List<Float> tailles = new ArrayList<>();
		PDFTextStripper lecteur = new PDFTextStripper() {
			@Override
			protected void processTextPosition(TextPosition position) {
				tailles.add(position.getFontSizeInPt());
			}
		};
		lecteur.getText(document);
		return Collections.max(tailles);
	}

	private static boolean contientCouleur(BufferedImage image, String couleur) {
		int rgb = Color.decode(couleur).getRGB();
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				if (image.getRGB(x, y) == rgb) {
					return true;
				}
			}
		}
		return false;
	}

	private static ContenuCv.Experience experience(int index) {
		String poste = "Poste-" + index + "-";
		return new ContenuCv.Experience(poste + "DEBUT", "Nordlys", "Paris", "2026-04", "", true, "",
				List.of("Développé un pipeline de données qui transfère les résultats vers l'entrepôt partagé.",
						"Réalisé des tests de contrôle en production avec le reste de l'équipe.", poste + "FIN"));
	}

	private static Cv cv(ModeleCv modele, PoliceCv police, LangueCv langue, String profil,
			List<ContenuCv.Experience> experiences, List<ContenuCv.Formation> formations) {
		ContenuCv.Identite identite = new ContenuCv.Identite("Élodie", "Dupont", "Data engineer", "Paris", null,
				"elodie@example.test", "", null, List.of(), List.of(new ContenuCv.Lien("Site", "https://example.test/elodie")));
		ContenuCv contenu = new ContenuCv(identite, profil, List.of(), List.of(), List.of(), experiences, formations,
				List.of(), List.of(), List.of(), new ContenuCv.Disponibilite(false, ""), Map.of());
		return new Cv(1L, new DemandeCv("CV de test", langue, modele, police, null, null, null, contenu), Instant.EPOCH);
	}

	private static Cv cvComplet(LangueCv langue) {
		return cvComplet(langue, null);
	}

	private static Cv cvComplet(LangueCv langue, String mobilite) {
		ContenuCv.Identite identite = new ContenuCv.Identite("Élodie", "Dupont", "Data engineer", "Paris", null,
				"elodie@example.test", "06 00 00 00 00", mobilite, List.of("B", "BE"),
				List.of(new ContenuCv.Lien("LinkedIn", "linkedin.com/in/elodie"), new ContenuCv.Lien("GitHub", "github.com/elodie"),
						new ContenuCv.Lien("Refusé", " javascript:alert(1)")));
		ContenuCv contenu = new ContenuCv(identite, "Profil de test",
				List.of(new ContenuCv.GroupeCompetences("Langages", List.of("SQL", "Python"))),
				List.of("Rigueur"), List.of("Randonnée"),
				List.of(new ContenuCv.Experience("Stage", "Nordlys", "Paris", "2026-04", "", false,
						"Maintenance de la plateforme.", List.of("Déployé le pipeline."))),
				List.of(new ContenuCv.Formation("Master MIAGE", "Paris Nanterre", "Nanterre", "Bien", "2024", "2026", false, "Parcours données.",
						List.of(new ContenuCv.PointFormation("Spécialisation", "Ingénierie des données"),
								new ContenuCv.PointFormation(" ", "Mémoire sur la qualité des données, noté 17/20"),
								new ContenuCv.PointFormation("Thème sans contenu", " ")))),
				List.of(new ContenuCv.Projet("Entrepôt de données", "example.test/projet", "2025-05", "2025-06", false,
								"Prototype d'entrepôt."),
						new ContenuCv.Projet("Titre sans lien", "jAvAsCrIpT:alert(2)", "", "", false, "")),
				List.of(new ContenuCv.Langue("Anglais", "C1")),
				List.of(new ContenuCv.Certification("Certificat SQL", "Organisme", "2026-05", "http://example.test/badge"),
						new ContenuCv.Certification("Titre sans lien", "", "", "javascript:alert(3)")),
				new ContenuCv.Disponibilite(false, "2026-12-01"), Map.of());
		return new Cv(1L, new DemandeCv("CV de test", langue, ModeleCv.CLASSIQUE, PoliceCv.INTER, null, null, null, contenu),
				Instant.EPOCH);
	}

	private static Cv avecReglages(Cv cv, ModeleCv modele, CouleurCv couleur, TailleCv taille) {
		return new Cv(1L, new DemandeCv(cv.getTitre(), cv.getLangue(), modele, null, couleur, taille,
				cv.getInterligne(), cv.getContenu()), Instant.EPOCH);
	}

	private static Stream<Arguments> modelesEtPolices() {
		return Arrays.stream(ModeleCv.values()).flatMap(modele ->
				Arrays.stream(PoliceCv.values()).map(police -> Arguments.of(modele, police)));
	}

	private static SpringTemplateEngine moteur() {
		ClassLoaderTemplateResolver gabarits = new ClassLoaderTemplateResolver();
		gabarits.setPrefix("templates/");
		gabarits.setSuffix(".html");
		gabarits.setTemplateMode(TemplateMode.HTML);
		gabarits.setCharacterEncoding(StandardCharsets.UTF_8.name());
		SpringTemplateEngine moteur = new SpringTemplateEngine();
		moteur.setTemplateResolver(gabarits);
		return moteur;
	}
}
