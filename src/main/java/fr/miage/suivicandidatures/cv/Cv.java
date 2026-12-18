package fr.miage.suivicandidatures.cv;

import java.time.Instant;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "cv")
public class Cv {

	static final int LONGUEUR_MAX_TITRE = 120;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "utilisateur_id", nullable = false, updatable = false)
	private Long utilisateurId;

	@Column(nullable = false, length = LONGUEUR_MAX_TITRE)
	private String titre;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 2)
	private LangueCv langue;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ModeleCv modele;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private PoliceCv police;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private CouleurCv couleur;

	@Convert(converter = TailleCv.Colonne.class)
	@Column(nullable = false, precision = 3, scale = 1)
	private TailleCv taille;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private InterligneCv interligne;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EnteteCv entete;

	/** Sections après le profil, dans l'ordre d'affichage (OrdreSections) ; null pour un CV d'avant ce réglage. */
	@Convert(converter = OrdreSections.class)
	@Column(name = "ordre_sections", length = 200)
	private List<String> ordreSections;

	@JdbcTypeCode(SqlTypes.JSON)
	@Convert(converter = ContenuCvJson.class)
	@Column(nullable = false)
	private ContenuCv contenu;

	@Column(name = "date_creation", nullable = false, updatable = false)
	private Instant dateCreation;

	@Column(name = "date_modification", nullable = false)
	private Instant dateModification;

	@Column(name = "date_amelioration_ia")
	private Instant dateAmeliorationIa;

	/** Date de la photo (PhotoCv), qui sert aussi de version à son adresse ; null sans photo. */
	@Column(name = "date_photo")
	private Instant datePhoto;

	/** Candidature pour laquelle ce CV est une copie adaptée ; null pour un CV ordinaire. */
	@Column(name = "candidature_id", updatable = false)
	private Long candidatureId;

	/** CV de base dont la copie adaptée est issue ; null s'il a été supprimé. */
	@Column(name = "cv_origine_id", updatable = false)
	private Long cvOrigineId;

	protected Cv() {
	}

	Cv(Long utilisateurId, DemandeCv demande, Instant maintenant) {
		this(utilisateurId, demande, maintenant, null);
	}

	Cv(Long utilisateurId, DemandeCv demande, Instant maintenant, Instant dateAmeliorationIa) {
		this.utilisateurId = utilisateurId;
		this.dateCreation = maintenant;
		this.dateAmeliorationIa = dateAmeliorationIa;
		modifier(demande, maintenant);
	}

	/** Copie adaptée à une candidature, faite à partir d'un CV de base. */
	static Cv adaptePour(Long candidatureId, Cv origine, DemandeCv copie, Instant maintenant) {
		Cv cv = new Cv(origine.utilisateurId, copie, maintenant, origine.dateAmeliorationIa);
		cv.candidatureId = candidatureId;
		cv.cvOrigineId = origine.id;
		return cv;
	}

	void modifier(DemandeCv demande, Instant maintenant) {
		titre = demande.titre();
		langue = demande.langue();
		modele = demande.modele();
		police = demande.policeEffective();
		couleur = demande.couleurEffective();
		taille = demande.tailleEffective();
		interligne = demande.interligneEffectif();
		// Sans ordre dans la demande (l'atelier n'envoie pas ce réglage), le CV garde le sien.
		if (demande.ordreSections() != null || ordreSections == null) {
			ordreSections = OrdreSections.normaliser(demande.ordreSections());
		}
		// De même pour l'en-tête, centré à la création.
		if (demande.entete() != null) {
			entete = demande.entete();
		} else if (entete == null) {
			entete = EnteteCv.CENTRE;
		}
		contenu = demande.contenu();
		dateModification = maintenant;
		if (dateAmeliorationIa == null && Boolean.TRUE.equals(demande.amelioreParIa())) {
			dateAmeliorationIa = maintenant;
		}
	}

	/** La photo vient d'être enregistrée, ou retirée : c'est une modification du CV. */
	void photoChangee(boolean presente, Instant maintenant) {
		datePhoto = presente ? maintenant : null;
		dateModification = maintenant;
	}

	Long getId() {
		return id;
	}

	String getTitre() {
		return titre;
	}

	LangueCv getLangue() {
		return langue;
	}

	ModeleCv getModele() {
		return modele;
	}

	PoliceCv getPolice() {
		return police;
	}

	CouleurCv getCouleur() {
		return couleur;
	}

	TailleCv getTaille() {
		return taille;
	}

	InterligneCv getInterligne() {
		return interligne;
	}

	EnteteCv getEntete() {
		return entete;
	}

	List<String> getOrdreSections() {
		return ordreSections == null ? OrdreSections.DEFAUT : ordreSections;
	}

	ContenuCv getContenu() {
		return contenu;
	}

	Instant getDateCreation() {
		return dateCreation;
	}

	Instant getDateModification() {
		return dateModification;
	}

	Instant getDateAmeliorationIa() {
		return dateAmeliorationIa;
	}

	Instant getDatePhoto() {
		return datePhoto;
	}

	Long getCandidatureId() {
		return candidatureId;
	}

	Long getCvOrigineId() {
		return cvOrigineId;
	}
}
