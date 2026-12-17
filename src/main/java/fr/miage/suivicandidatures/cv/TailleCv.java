package fr.miage.suivicandidatures.cv;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Taille du texte en points, de 9 à 12 par demi-point, comme dans un traitement de texte.
 * Le CV et la lettre en tirent toutes leurs autres tailles (en em). En JSON : un nombre, 10 ou 10.5.
 */
public record TailleCv(@JsonValue double points) {

	/** Taille d'un nouveau CV. */
	public static final TailleCv DEFAUT_CV = new TailleCv(10);
	/** Taille d'une lettre tant que le candidat n'en a pas choisi : elle ne suit pas celle du CV. */
	public static final TailleCv DEFAUT_LETTRE = new TailleCv(11);

	public TailleCv {
		if (points < 9 || points > 12 || points * 2 != Math.rint(points * 2)) {
			throw new IllegalArgumentException("Taille de police autorisée : de 9 à 12 points, par demi-point.");
		}
	}

	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	static TailleCv de(double points) {
		return new TailleCv(points);
	}

	/** Pour le style de l'article : « 10pt », « 10.5pt ». */
	public String css() {
		return BigDecimal.valueOf(points).stripTrailingZeros().toPlainString() + "pt";
	}

	/** Colonne NUMERIC(3,1) ; null pour une lettre sans taille choisie. */
	@Converter
	public static class Colonne implements AttributeConverter<TailleCv, BigDecimal> {

		@Override
		public BigDecimal convertToDatabaseColumn(TailleCv taille) {
			return taille == null ? null : BigDecimal.valueOf(taille.points());
		}

		@Override
		public TailleCv convertToEntityAttribute(BigDecimal points) {
			return points == null ? null : new TailleCv(points.doubleValue());
		}
	}
}
