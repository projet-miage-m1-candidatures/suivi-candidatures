package fr.miage.suivicandidatures.analyses;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
class GrillesOffre {

	static final String VERSION_GRILLE = "v5";

	private final JdbcTemplate jdbc;
	private final JsonMapper json;

	GrillesOffre(JdbcTemplate jdbc, JsonMapper json) {
		this.jdbc = jdbc;
		this.json = json;
	}

	@Transactional(isolation = Isolation.READ_COMMITTED)
	/** La grille dépend aussi de la langue du CV : ses variantes sont écrites dans cette langue. */
	List<GrilleOffre.Exigence> obtenir(Long candidat, String langue, String texte,
			Supplier<List<GrilleOffre.Exigence>> construire) {
		String empreinte = empreinte(langue, texte);
		var existante = lire(candidat, empreinte);
		if (existante.isPresent()) {
			return existante.get();
		}

		// Le second accès voit l'insertion d'une requête concurrente, y compris depuis une autre instance.
		jdbc.queryForList("select pg_advisory_xact_lock(hashtextextended(?, 0))", candidat + ":" + empreinte);
		return lire(candidat, empreinte).orElseGet(() -> {
			var exigences = construire.get();
			jdbc.update("""
					insert into grille_offre (utilisateur_id, empreinte, exigences) values (?, ?, cast(? as jsonb))
					""", candidat, empreinte, json.writeValueAsString(exigences));
			return exigences;
		});
	}

	private Optional<List<GrilleOffre.Exigence>> lire(Long candidat, String empreinte) {
		return jdbc.query("""
				select exigences::text from grille_offre where utilisateur_id = ? and empreinte = ?
				""", (rs, i) -> json.readValue(rs.getString(1), new TypeReference<List<GrilleOffre.Exigence>>() {}),
				candidat, empreinte).stream().findFirst();
	}

	private static String empreinte(String langue, String texte) {
		try {
			byte[] octets = (VERSION_GRILLE + ":" + langue + ":" + TexteCv.normaliser(texte)).getBytes(StandardCharsets.UTF_8);
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
		} catch (NoSuchAlgorithmException erreur) {
			throw new IllegalStateException("SHA-256 indisponible", erreur);
		}
	}
}
