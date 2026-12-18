package fr.miage.suivicandidatures.cv;

import java.text.BreakIterator;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class CvService {

	private static final String SUFFIXE_COPIE = " (copie)";
	private static final int LONGUEUR_MAX_ENTREPRISE_TITRE = 50;

	private final CvRepository cvs;
	private final PhotoCvRepository photos;

	CvService(CvRepository cvs, PhotoCvRepository photos) {
		this.cvs = cvs;
		this.photos = photos;
	}

	@Transactional(readOnly = true)
	List<Cv> lister(Long candidatId) {
		return cvs.findAllByUtilisateurIdOrderByDateModificationDescIdDesc(candidatId);
	}

	@Transactional(readOnly = true)
	Cv lire(Long candidatId, Long id) {
		return cvs.findByIdAndUtilisateurId(id, candidatId).orElseThrow(CvService::cvIntrouvable);
	}

	@Transactional
	Cv creer(Long candidatId, DemandeCv demande) {
		verifierLongueurTitre(demande.titre());
		return cvs.save(new Cv(candidatId, demande, maintenant()));
	}

	@Transactional
	Cv enregistrer(Long candidatId, Long id, DemandeCv demande) {
		Cv cv = trouverPourEcriture(candidatId, id);
		verifierLongueurTitre(demande.titre());
		cv.modifier(demande, maintenant());
		return cv;
	}

	@Transactional
	void supprimer(Long candidatId, Long id) {
		cvs.delete(trouverPourEcriture(candidatId, id));
	}

	@Transactional
	Cv dupliquer(Long candidatId, Long id) {
		Cv source = lire(candidatId, id);
		DemandeCv copie = new DemandeCv(titreDeCopie(source.getTitre()), source.getLangue(),
				source.getModele(), source.getPolice(), source.getCouleur(), source.getTaille(),
				source.getInterligne(), source.getContenu(), null, source.getOrdreSections(), source.getEntete());
		return avecPhotoDe(source, cvs.save(new Cv(candidatId, copie, maintenant(), source.getDateAmeliorationIa())));
	}

	@Transactional(readOnly = true)
	Optional<Cv> adapte(Long candidatId, Long candidatureId) {
		return cvs.findByCandidatureIdAndUtilisateurId(candidatureId, candidatId);
	}

	/**
	 * La copie du CV adaptée à la candidature : celle qui existe déjà, sinon une copie de cvId titrée
	 * « Titre — Entreprise ». Le CV de base n'est jamais modifié.
	 */
	@Transactional
	Cv adapter(Long candidatId, Long candidatureId, String entreprise, Long cvId) {
		Optional<Cv> existant = adapte(candidatId, candidatureId);
		if (existant.isPresent()) {
			return existant.get();
		}
		Cv source = lire(candidatId, cvId);
		String suffixe = " — " + couper(entreprise.strip(), LONGUEUR_MAX_ENTREPRISE_TITRE);
		DemandeCv copie = new DemandeCv(avecSuffixe(source.getTitre(), suffixe), source.getLangue(),
				source.getModele(), source.getPolice(), source.getCouleur(), source.getTaille(),
				source.getInterligne(), source.getContenu(), null, source.getOrdreSections(), source.getEntete());
		return avecPhotoDe(source, cvs.save(Cv.adaptePour(candidatureId, source, copie, maintenant())));
	}

	/** Photo du CV : son image JPEG, ou rien s'il n'en a pas. */
	@Transactional(readOnly = true)
	Optional<byte[]> photo(Long candidatId, Long id) {
		return photo(lire(candidatId, id));
	}

	@Transactional
	Cv changerPhoto(Long candidatId, Long id, byte[] image) {
		PhotoCv.verifier(image);
		Cv cv = trouverPourEcriture(candidatId, id);
		photos.findById(cv.getId()).ifPresentOrElse(photo -> photo.remplacer(image),
				() -> photos.save(new PhotoCv(cv.getId(), image)));
		cv.photoChangee(true, maintenant());
		return cv;
	}

	@Transactional
	Cv retirerPhoto(Long candidatId, Long id) {
		Cv cv = trouverPourEcriture(candidatId, id);
		if (cv.getDatePhoto() != null) {
			photos.deleteById(cv.getId());
			cv.photoChangee(false, maintenant());
		}
		return cv;
	}

	private Optional<byte[]> photo(Cv cv) {
		return cv.getDatePhoto() == null ? Optional.empty() : photos.findById(cv.getId()).map(PhotoCv::getImage);
	}

	/** Une copie (dupliquée ou adaptée) reprend la photo de son CV d'origine. */
	private Cv avecPhotoDe(Cv source, Cv copie) {
		photo(source).ifPresent(image -> {
			photos.save(new PhotoCv(copie.getId(), image));
			copie.photoChangee(true, copie.getDateModification());
		});
		return copie;
	}

	private Cv trouverPourEcriture(Long candidatId, Long id) {
		return cvs.findForUpdateByIdAndUtilisateurId(id, candidatId).orElseThrow(CvService::cvIntrouvable);
	}

	private static ResponseStatusException cvIntrouvable() {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ce CV n'existe pas.");
	}

	private static void verifierLongueurTitre(String titre) {
		// PostgreSQL compte les points de code, pas les unités UTF-16 d'une String Java.
		if (titre.codePointCount(0, titre.length()) > Cv.LONGUEUR_MAX_TITRE) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Le titre du CV doit contenir au plus " + Cv.LONGUEUR_MAX_TITRE + " caractères.");
		}
	}

	private static String titreDeCopie(String titre) {
		return avecSuffixe(titre, SUFFIXE_COPIE);
	}

	private static String avecSuffixe(String titre, String suffixe) {
		return couper(titre.stripTrailing(), Cv.LONGUEUR_MAX_TITRE - suffixe.codePointCount(0, suffixe.length()))
				.stripTrailing() + suffixe;
	}

	/** Coupe à longueurMax points de code, sans couper un caractère composé (emoji, accent combiné). */
	private static String couper(String texte, int longueurMax) {
		if (texte.codePointCount(0, texte.length()) <= longueurMax) {
			return texte;
		}
		int limite = texte.offsetByCodePoints(0, longueurMax);
		BreakIterator caracteres = BreakIterator.getCharacterInstance(Locale.ROOT);
		caracteres.setText(texte);
		return texte.substring(0, caracteres.isBoundary(limite) ? limite : caracteres.preceding(limite));
	}

	private static Instant maintenant() {
		return Instant.now().truncatedTo(ChronoUnit.MICROS);
	}
}
