package fr.miage.suivicandidatures.lettres;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import fr.miage.suivicandidatures.analyses.AnalysePourLettre;
import fr.miage.suivicandidatures.analyses.AnalysePourLettre.Source;
import fr.miage.suivicandidatures.candidatures.Candidature;
import fr.miage.suivicandidatures.candidatures.CandidatureService;
import fr.miage.suivicandidatures.commun.ApiException;
import fr.miage.suivicandidatures.commun.ia.AssistantIa;
import fr.miage.suivicandidatures.cv.CvPourLettre;
import fr.miage.suivicandidatures.cv.MoteurPdf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lettre de motivation d'une candidature, rédigée par l'IA à partir de la dernière analyse
 * (le CV adapté à l'offre), puis modifiée par le candidat.
 * Pas de @Transactional : l'appel à l'IA peut durer et ne doit pas garder de connexion ouverte.
 */
@Service
class LettreService {

	private static final Logger LOG = LoggerFactory.getLogger(LettreService.class);

	private final CandidatureService candidatures;
	private final LettreMotivationRepository lettres;
	private final AnalysePourLettre analyses;
	private final AssistantIa assistant;
	private final LettrePdf pdf;
	private final CvPourLettre cvs;
	private final JsonMapper json;
	private final String nomModele;

	LettreService(CandidatureService candidatures, LettreMotivationRepository lettres, AnalysePourLettre analyses,
			AssistantIa assistant, LettrePdf pdf, CvPourLettre cvs, JsonMapper json,
			@Value("${ia.fournisseur:faux}") String fournisseur, @Value("${ia.modele:}") String modele) {
		this.candidatures = candidatures;
		this.lettres = lettres;
		this.analyses = analyses;
		this.assistant = assistant;
		this.pdf = pdf;
		this.cvs = cvs;
		this.json = json;
		this.nomModele = "faux".equals(fournisseur) ? "démonstration" : modele;
	}

	/** La lettre enregistrée, sans appel à l'IA : vide s'il n'y en a pas encore. */
	Optional<LettreMotivation> lire(Long candidatureId) {
		candidatures.trouver(candidatureId); // 404 si la candidature n'est pas au candidat connecté
		return lettres.findByCandidatureId(candidatureId);
	}

	/** Toutes les lettres du candidat connecté, la dernière modifiée en premier (deux requêtes, sans IA). */
	List<LettreResume> lister() {
		Map<Long, Candidature> parId = candidatures.lister(null).stream()
				.collect(Collectors.toMap(Candidature::getId, Function.identity()));
		if (parId.isEmpty()) {
			return List.of();
		}
		return lettres.findAllByCandidatureIdInOrderByDateModificationDesc(parId.keySet()).stream()
				.map(lettre -> LettreResume.de(lettre, parId.get(lettre.getCandidatureId())))
				.toList();
	}

	/** Rédige (ou réécrit entièrement) la lettre à partir de la dernière analyse. */
	LettreMotivation generer(Long candidatureId) {
		Candidature c = candidatures.trouver(candidatureId);
		Source source = source(c);
		JsonNode reponse = demander(PromptLettre.complete(json, c.getIntitule(), c.getEntreprise(), c.getLieu(), source),
				Partie.values());
		ContenuLettre contenu = new ContenuLettre(texte(reponse, Partie.OBJET), texte(reponse, Partie.ACCROCHE),
				texte(reponse, Partie.CORPS), texte(reponse, Partie.CONCLUSION), texte(reponse, Partie.POLITESSE));
		LettreMotivation lettre = lettres.findByCandidatureId(candidatureId)
				.orElseGet(() -> new LettreMotivation(candidatureId));
		lettre.rediger(contenu, source.analyseId(), nomModele);
		return lettres.save(lettre);
	}

	/** Réécrit une seule partie ; les autres restent telles que le candidat les a laissées. */
	LettreMotivation regenerer(Long candidatureId, Partie partie) {
		Candidature c = candidatures.trouver(candidatureId);
		LettreMotivation lettre = lettres.findByCandidatureId(candidatureId)
				.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Rédigez d'abord la lettre."));
		Source source = source(c);
		ContenuLettre actuelle = lettre.contenu();
		JsonNode reponse = demander(PromptLettre.partie(json, c.getIntitule(), c.getEntreprise(), c.getLieu(),
				source, actuelle, partie), partie);
		lettre.rediger(actuelle.avec(partie, texte(reponse, partie)), source.analyseId(), nomModele);
		return lettres.save(lettre);
	}

	/** Enregistre le texte du candidat ; crée la lettre s'il l'écrit sans l'IA. */
	LettreMotivation enregistrer(Long candidatureId, ContenuLettre contenu) {
		candidatures.trouver(candidatureId);
		LettreMotivation lettre = lettres.findByCandidatureId(candidatureId)
				.orElseGet(() -> new LettreMotivation(candidatureId));
		lettre.remplacer(contenu);
		return lettres.save(lettre);
	}

	/** Police, couleur, taille, interligne : la lettre doit déjà exister. */
	LettreMotivation mettreEnForme(Long candidatureId, MiseEnForme miseEnForme) {
		candidatures.trouver(candidatureId);
		LettreMotivation lettre = lettres.findByCandidatureId(candidatureId)
				.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Rédigez d'abord la lettre."));
		lettre.mettreEnForme(miseEnForme);
		return lettres.save(lettre);
	}

	/** PDF de la lettre, daté du jour (heure de Paris). */
	LettrePdf.Fichier pdf(Long candidatureId) {
		Candidature c = candidatures.trouver(candidatureId);
		return pdf.generer(c, redigee(candidatureId), LocalDate.now(ZoneId.of("Europe/Paris")));
	}

	/**
	 * L'archive à envoyer : la lettre et le CV de la dernière analyse, celui que le dossier affiche.
	 * Sans analyse, ou si ce CV a été supprimé, l'archive ne contient que la lettre.
	 */
	LettrePdf.Fichier archive(Long candidatureId) {
		Candidature c = candidatures.trouver(candidatureId);
		LettrePdf.Fichier lettre = pdf.generer(c, redigee(candidatureId), LocalDate.now(ZoneId.of("Europe/Paris")));
		Optional<CvPourLettre.Pdf> cv = analyses.derniere(c.getUtilisateurId(), c.getOffreId(), c.getIntitule(),
				c.getEntreprise()).flatMap(source -> cvs.pdf(c.getUtilisateurId(), source.cvId()));
		ByteArrayOutputStream octets = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(octets)) {
			if (cv.isPresent()) {
				ajouter(zip, cv.get().nom(), cv.get().contenu());
			}
			ajouter(zip, lettre.nom(), lettre.contenu());
		} catch (IOException erreur) {
			throw new UncheckedIOException(erreur);
		}
		return new LettrePdf.Fichier("Candidature-" + MoteurPdf.nomDeFichier(c.getEntreprise(), "Entreprise") + ".zip",
				octets.toByteArray());
	}

	private static void ajouter(ZipOutputStream zip, String nom, byte[] contenu) throws IOException {
		zip.putNextEntry(new ZipEntry(nom));
		zip.write(contenu);
		zip.closeEntry();
	}

	/** La feuille du PDF en HTML, pour la vignette de « Mes lettres ». */
	String apercu(Long candidatureId) {
		Candidature c = candidatures.trouver(candidatureId);
		return pdf.apercu(c, redigee(candidatureId), LocalDate.now(ZoneId.of("Europe/Paris")));
	}

	private LettreMotivation redigee(Long candidatureId) {
		return lettres.findByCandidatureId(candidatureId)
				.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Rédigez d'abord la lettre."));
	}

	private Source source(Candidature c) {
		return analyses.derniere(c.getUtilisateurId(), c.getOffreId(), c.getIntitule(), c.getEntreprise())
				.orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
						"Analysez d'abord votre CV face à cette offre : la lettre s'appuie sur ce CV."));
	}

	/** Deux essais : un JSON illisible, une partie vide ou trop longue fait redemander l'IA une fois. */
	private JsonNode demander(String demande, Partie... attendues) {
		for (int essai = 1; essai <= 2; essai++) {
			JsonNode objet = lire(assistant.genererJsonRapide(PromptLettre.SYSTEME, demande));
			if (objet != null && complet(objet, attendues)) {
				return objet;
			}
			LOG.warn("Lettre (essai {}) : réponse illisible ou incomplète", essai);
		}
		throw new ApiException(HttpStatus.BAD_GATEWAY, "La lettre n'a pas pu être rédigée. Réessayez dans un instant.");
	}

	private static boolean complet(JsonNode objet, Partie... attendues) {
		for (Partie partie : attendues) {
			String texte = texte(objet, partie);
			if (texte.isEmpty() || texte.length() > partie.longueurMax()) {
				return false;
			}
		}
		return true;
	}

	private JsonNode lire(String reponse) {
		if (reponse == null || reponse.isBlank()) {
			return null;
		}
		String texte = reponse.strip();
		if (texte.startsWith("```") && texte.endsWith("```") && texte.indexOf('\n') >= 0) {
			texte = texte.substring(texte.indexOf('\n') + 1, texte.length() - 3).strip();
		}
		try {
			JsonNode objet = json.readTree(texte);
			return objet != null && objet.isObject() ? objet : null;
		} catch (JacksonException erreur) {
			return null;
		}
	}

	private static String texte(JsonNode reponse, Partie partie) {
		JsonNode valeur = reponse.path(partie.cle());
		return valeur.isString() ? valeur.asString().strip() : "";
	}
}
