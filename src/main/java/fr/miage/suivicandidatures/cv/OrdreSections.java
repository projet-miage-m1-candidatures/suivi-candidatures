package fr.miage.suivicandidatures.cv;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Ordre des sections du CV, un réglage comme la police ou l'interligne. Le profil n'en fait pas partie : il reste
 * toujours en tête, sous l'en-tête. Enregistré « competences,experiences,… » ; une liste incomplète (ou absente,
 * pour un CV enregistré avant ce réglage) est complétée dans l'ordre par défaut. Comme normaliserOrdre (cv-rendu.js).
 */
@Converter
public class OrdreSections implements AttributeConverter<List<String>, String> {

	/** L'ordre des étapes du formulaire. Les noms sont ceux des fragments de sections.html. */
	static final List<String> DEFAUT = List.of("competences", "experiences", "projets", "formations", "certifications",
			"langues", "centresInteret");
	/** Ce que DemandeCv accepte pour chaque élément de l'ordre. */
	static final String SECTION = "competences|experiences|projets|formations|certifications|langues|centresInteret";
	/** Deux colonnes (Élégant) : le parcours à droite, les autres sections dans l'encadré, chacune dans cet ordre. */
	static final Set<String> PRINCIPALES = Set.of("experiences", "projets", "formations");

	static List<String> normaliser(List<String> ordre) {
		Set<String> sections = new LinkedHashSet<>();
		if (ordre != null) {
			ordre.stream().filter(DEFAUT::contains).forEach(sections::add);
		}
		sections.addAll(DEFAUT);
		return List.copyOf(sections);
	}

	@Override
	public String convertToDatabaseColumn(List<String> ordre) {
		return String.join(",", normaliser(ordre));
	}

	@Override
	public List<String> convertToEntityAttribute(String colonne) {
		return normaliser(colonne == null ? null : Arrays.asList(colonne.split(",")));
	}
}
