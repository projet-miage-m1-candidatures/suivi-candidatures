package fr.miage.suivicandidatures.lettres;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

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
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** Vrai moteur PDF et vraies polices ; seuls le CV et l'analyse sont simulés. */
class LettrePdfTests {

	private static final LocalDate JOUR = LocalDate.of(2026, 11, 30);
	private static final Entete INES = new Entete("Inès Garnier",
			List.of("Lyon · 06 00 00 00 00 · ines.garnier@exemple.fr", "https://www.linkedin.com/in/ines"), "Lyon",
			PoliceCv.GELASIO, CouleurCv.BORDEAUX, InterligneCv.NORMAL);

	private final CvPourLettre cvs = mock(CvPourLettre.class);
	private final AnalysePourLettre analyses = mock(AnalysePourLettre.class);
	private final LettrePdf pdf;
	private final Candidature candidature = new Candidature(7L, 59L, "Data Engineer", "Carrefour", "91300 Massy", null, null);

	LettrePdfTests() throws IOException {
		pdf = new LettrePdf(moteur(), new MoteurPdf(), cvs, analyses);
	}

	private void analyse(String langue) {
		Source source = new Source(42L, 5L, "CV Data", langue, "{}", "Offre", List.of(), List.of());
		when(analyses.parId(7L, 42L)).thenReturn(Optional.of(source));
		when(cvs.entete(7L, 5L, "{}")).thenReturn(INES);
	}

	private static LettreMotivation lettre(String corps) {
		LettreMotivation lettre = new LettreMotivation(1L);
		lettre.rediger(new ContenuLettre("Candidature : alternance Data Engineer", "Votre offre rejoint mon projet.",
				corps, "Je suis disponible pour un entretien.", "Veuillez agréer mes salutations distinguées."), 42L, "test");
		return lettre;
	}

	@Test
	void uneLettreCourteTientSurUnePageAvecLEnTeteDuCvEtLaPoliceChoisie() throws IOException {
		analyse("FR");
		LettreMotivation lettre = lettre("J'ai construit des pipelines SQL.\nDeuxième paragraphe.");
		lettre.mettreEnForme(new MiseEnForme(PoliceCv.LORA, null, null, null));

		LettrePdf.Fichier fichier = pdf.generer(candidature, lettre, JOUR);

		assertThat(fichier.nom()).isEqualTo("Lettre-Ines-Garnier-Carrefour.pdf");
		try (PDDocument document = Loader.loadPDF(fichier.contenu())) {
			assertThat(document.getNumberOfPages()).isEqualTo(1);
			String texte = new PDFTextStripper().getText(document);
			assertThat(texte).contains("Inès Garnier", "ines.garnier@exemple.fr", "Carrefour", "91300 Massy",
					"Lyon, le 30 novembre 2026", "Objet : Candidature : alternance Data Engineer", "Madame, Monsieur,",
					"J'ai construit des pipelines SQL.", "Deuxième paragraphe.", "Veuillez agréer mes salutations distinguées.");
			assertThat(polices(document)).isNotEmpty().allMatch(nom -> nom.contains("Lora"));
		}
	}

	@Test
	void uneLettreTropLonguePasseSurUneDeuxiemePage() throws IOException {
		analyse("FR");
		String corps = String.join("\n\n", Collections.nCopies(12,
				"J'ai conçu et maintenu des chaînes de traitement de données en Python et en SQL, testées et documentées, "
						+ "pour des équipes métier qui en dépendaient chaque matin."));

		try (PDDocument document = Loader.loadPDF(pdf.generer(candidature, lettre(corps), JOUR).contenu())) {
			assertThat(document.getNumberOfPages()).isEqualTo(2);
		}
	}

	@Test
	void enAnglaisLesFormulesFixesSontEnAnglais() throws IOException {
		analyse("EN");

		try (PDDocument document = Loader.loadPDF(pdf.generer(candidature, lettre("Body."), JOUR).contenu())) {
			assertThat(new PDFTextStripper().getText(document))
					.contains("Lyon, 30 November 2026", "Subject: Candidature", "Dear Hiring Manager,");
		}
	}

	@Test
	void sansAnalyseLaLettreSortQuandMemeAvecLaMiseEnFormeParDefaut() throws IOException {
		when(analyses.parId(any(), any())).thenReturn(Optional.empty());
		when(analyses.derniere(any(), any(), any(), any())).thenReturn(Optional.empty());
		when(cvs.entete(7L, null, null)).thenReturn(new Entete("", List.of(), "", PoliceCv.SOURCE_SERIF_4,
				CouleurCv.BLEU, InterligneCv.NORMAL));

		LettrePdf.Fichier fichier = pdf.generer(candidature, lettre("Corps."), JOUR);

		assertThat(fichier.nom()).isEqualTo("Lettre-Candidat-Carrefour.pdf");
		try (PDDocument document = Loader.loadPDF(fichier.contenu())) {
			assertThat(new PDFTextStripper().getText(document)).startsWith("Carrefour").contains("Le 30 novembre 2026");
		}
	}

	@Test
	void lApercuEstLaFeuilleDuPdfSansLesReglagesDImpression() {
		analyse("FR");
		LettreMotivation lettre = lettre("<script>alert(1)</script> & SQL");

		String apercu = pdf.apercu(candidature, lettre, JOUR);

		// Sans taille choisie, la lettre est en 11 points, quelle que soit la taille du CV.
		assertThat(apercu).contains("<article class=\"lettre-feuille\"", "font-size: 11pt; --l-police: &#39;Gelasio&#39;", "Inès Garnier",
				"Lyon, le 30 novembre 2026", "&lt;script&gt;alert(1)&lt;/script&gt; &amp; SQL")
				.doesNotContain("@page", "<script>");
	}

	@Test
	void appliqueLaTailleChoisieEnPoints() {
		analyse("FR");
		LettreMotivation lettre = lettre("Corps.");
		lettre.mettreEnForme(new MiseEnForme(null, null, new TailleCv(10.5), null));

		assertThat(pdf.apercu(candidature, lettre, JOUR)).contains("font-size: 10.5pt;");
	}

	@Test
	void laDateGardeSeulementLaVilleDuCv() {
		assertThat(LettrePdf.date("Lyon (69)", JOUR, false)).isEqualTo("Lyon, le 30 novembre 2026");
		assertThat(LettrePdf.date("Paris, France", JOUR, true)).isEqualTo("Paris, 30 November 2026");
		assertThat(LettrePdf.date(" ", JOUR, false)).isEqualTo("Le 30 novembre 2026");
	}

	private static List<String> polices(PDDocument document) throws IOException {
		List<String> noms = new ArrayList<>();
		for (var page : document.getPages()) {
			PDResources ressources = page.getResources();
			for (COSName nom : ressources.getFontNames()) {
				noms.add(ressources.getFont(nom).getName());
			}
		}
		return noms;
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
