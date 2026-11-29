package fr.miage.suivicandidatures.cv;

import java.io.IOException;
import java.util.regex.Pattern;

import fr.miage.suivicandidatures.commun.ApiException;
import org.apache.pdfbox.Loader;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Accès au CV et aux règles de réécriture utilisés par l'analyse. */
@Service
public class CvPourAnalyse {

	private static final Pattern DATE = Pattern.compile(DatesCv.ANNEE_MOIS);

	private final CvService cvs;
	private final CvPdf pdf;
	private final JsonMapper json;

	CvPourAnalyse(CvService cvs, CvPdf pdf, JsonMapper json) {
		this.cvs = cvs;
		this.pdf = pdf;
		this.json = json;
	}

	public Instantane charger(Long candidatId, Long cvId) {
		Cv cv = cvs.lire(candidatId, cvId);
		try (var document = Loader.loadPDF(pdf.generer(cv))) {
			return new Instantane(cv.getId(), cv.getTitre(), cv.getLangue().name(),
					json.valueToTree(cv.getContenu()), document.getNumberOfPages(), cv.getModele().deuxColonnes());
		} catch (IOException erreur) {
			throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Le PDF du CV n'a pas pu être lu.");
		}
	}

	public static boolean dateAuFormatCv(String date) {
		return DATE.matcher(date).matches();
	}

	public record Instantane(Long id, String titre, String langue, JsonNode contenu, int pages, boolean deuxColonnes) {

		public String verifierReecriture(String chemin, String avant, String apres) {
			return AmeliorationsCv.verifierProposition(contenu, chemin, avant, apres);
		}
	}
}
