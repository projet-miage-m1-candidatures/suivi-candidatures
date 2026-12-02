package fr.miage.suivicandidatures.commun;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Traitements lancés en arrière-plan. Un appel à l'IA peut dépasser 30 s, or Heroku coupe une requête restée sans
 * réponse au bout de 30 s. Le navigateur lance donc le travail, puis demande toutes les 2 s s'il est terminé.
 * Les travaux sont gardés en mémoire (un seul serveur) : un redémarrage les perd et le navigateur propose de relancer.
 * Chaque feature déclare le sien (son nom dans les messages, ses propres fils d'exécution).
 */
public abstract class Travaux<T> {

	private static final Logger LOG = LoggerFactory.getLogger(Travaux.class);
	/** Un travail terminé reste lisible ce temps-là, puis il est oublié. */
	static final Duration CONSERVATION = Duration.ofMinutes(10);

	private final String introuvable;
	private final String echec;
	private final Map<UUID, Travail<T>> travaux = new ConcurrentHashMap<>();
	private final ExecutorService executeur = Executors.newFixedThreadPool(4);

	/**
	 * @param introuvable message d'un travail inconnu, oublié ou d'un autre candidat (« Cette analyse n'existe plus. Relancez-la. »)
	 * @param echec       message d'une erreur imprévue
	 */
	protected Travaux(String introuvable, String echec) {
		this.introuvable = introuvable;
		this.echec = echec;
	}

	public UUID lancer(Long candidat, Supplier<T> tache) {
		oublierLesAnciens();
		UUID id = UUID.randomUUID();
		travaux.put(id, new Travail<>(candidat, Etat.enCours(), null));
		executeur.execute(() -> travaux.put(id, new Travail<>(candidat, executer(tache), Instant.now())));
		return id;
	}

	/** L'état d'un travail du candidat ; 404 s'il n'existe pas, s'il est oublié ou s'il appartient à un autre candidat. */
	public Etat<T> lire(Long candidat, UUID id) {
		Travail<T> travail = travaux.get(id);
		if (travail == null || !travail.candidat().equals(candidat)) {
			throw new ApiException(HttpStatus.NOT_FOUND, introuvable);
		}
		return travail.etat();
	}

	private Etat<T> executer(Supplier<T> tache) {
		try {
			return Etat.termine(tache.get());
		} catch (ApiException erreur) {
			return Etat.echec(erreur.getStatut().value(), erreur.getMessage());
		} catch (ResponseStatusException erreur) {
			return Etat.echec(erreur.getStatusCode().value(), erreur.getReason());
		} catch (RuntimeException erreur) {
			LOG.error("Travail en arrière-plan impossible", erreur);
			return Etat.echec(500, echec);
		}
	}

	private void oublierLesAnciens() {
		Instant limite = Instant.now().minus(CONSERVATION);
		travaux.values().removeIf(travail -> travail.fin() != null && travail.fin().isBefore(limite));
	}

	@PreDestroy
	void arreter() {
		executeur.shutdownNow();
	}

	private record Travail<T>(Long candidat, Etat<T> etat, Instant fin) {
	}

	/** EN_COURS, puis TERMINE (avec le résultat) ou ECHEC (avec le statut HTTP et le message à afficher). */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Etat<T>(String etat, T resultat, Integer statut, String detail) {

		static <T> Etat<T> enCours() {
			return new Etat<>("EN_COURS", null, null, null);
		}

		static <T> Etat<T> termine(T resultat) {
			return new Etat<>("TERMINE", resultat, null, null);
		}

		static <T> Etat<T> echec(int statut, String detail) {
			return new Etat<>("ECHEC", null, statut, detail);
		}
	}
}
