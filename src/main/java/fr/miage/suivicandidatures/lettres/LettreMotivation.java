package fr.miage.suivicandidatures.lettres;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import fr.miage.suivicandidatures.cv.CouleurCv;
import fr.miage.suivicandidatures.cv.InterligneCv;
import fr.miage.suivicandidatures.cv.PoliceCv;
import fr.miage.suivicandidatures.cv.TailleCv;

/** Lettre de motivation d'une candidature (une seule par candidature). */
@Entity
@Table(name = "lettre_motivation")
public class LettreMotivation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "candidature_id", nullable = false, unique = true, updatable = false)
	private Long candidatureId;

	/** Analyse (CV + offre) utilisée par l'IA ; null pour une lettre écrite à la main ou une analyse supprimée. */
	@Column(name = "analyse_id")
	private Long analyseId;

	@Column(nullable = false, length = 300)
	private String objet;

	@Column(nullable = false, length = 2000)
	private String accroche;

	@Column(nullable = false, length = 6000)
	private String corps;

	@Column(nullable = false, length = 2000)
	private String conclusion;

	@Column(nullable = false, length = 500)
	private String politesse;

	/** Dernier modèle d'IA utilisé ; null si l'IA n'a jamais écrit cette lettre. */
	@Column(length = 100)
	private String modele;

	// Mise en forme : null suit le CV dont la lettre est issue.
	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private PoliceCv police;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private CouleurCv couleur;

	@Convert(converter = TailleCv.Colonne.class)
	@Column(precision = 3, scale = 1)
	private TailleCv taille;

	@Enumerated(EnumType.STRING)
	@Column(length = 30)
	private InterligneCv interligne;

	@Column(name = "date_creation", nullable = false, updatable = false)
	private Instant dateCreation;

	@Column(name = "date_modification", nullable = false)
	private Instant dateModification;

	protected LettreMotivation() {
		// requis par JPA
	}

	LettreMotivation(Long candidatureId) {
		this.candidatureId = candidatureId;
		this.dateCreation = maintenant();
	}

	/** Texte rédigé par l'IA à partir d'une analyse. */
	void rediger(ContenuLettre contenu, Long analyseId, String modele) {
		remplacer(contenu);
		this.analyseId = analyseId;
		this.modele = modele;
	}

	/** Texte modifié par le candidat. */
	void remplacer(ContenuLettre contenu) {
		ContenuLettre propre = contenu.nettoyer();
		objet = propre.objet();
		accroche = propre.accroche();
		corps = propre.corps();
		conclusion = propre.conclusion();
		politesse = propre.politesse();
		dateModification = maintenant();
	}

	void mettreEnForme(MiseEnForme miseEnForme) {
		police = miseEnForme.police();
		couleur = miseEnForme.couleur();
		taille = miseEnForme.taille();
		interligne = miseEnForme.interligne();
		dateModification = maintenant();
	}

	MiseEnForme miseEnForme() {
		return new MiseEnForme(police, couleur, taille, interligne);
	}

	ContenuLettre contenu() {
		return new ContenuLettre(objet, accroche, corps, conclusion, politesse);
	}

	private static Instant maintenant() {
		return Instant.now().truncatedTo(ChronoUnit.MICROS);
	}

	public Long getId() { return id; }
	public Long getCandidatureId() { return candidatureId; }
	public Long getAnalyseId() { return analyseId; }
	public String getModele() { return modele; }
	public Instant getDateCreation() { return dateCreation; }
	public Instant getDateModification() { return dateModification; }
}
