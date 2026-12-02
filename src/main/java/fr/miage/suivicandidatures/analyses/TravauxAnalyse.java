package fr.miage.suivicandidatures.analyses;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.annotation.JsonInclude;
import fr.miage.suivicandidatures.commun.ApiException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Analyses lancées en arrière-plan. Une analyse appelle l'IA deux fois et peut dépasser 30 s, or Heroku coupe une requête
 * restée sans réponse au bout de 30 s. Le navigateur lance donc le travail, puis demande toutes les 2 s s'il est terminé.
 * Les travaux sont gardés en mémoire (un seul serveur) : un redémarrage les perd et le navigateur propose de relancer.
 */
@Component
class TravauxAnalyse {

	private static final Logger LOG = LoggerFactory.getLogger(TravauxAnalyse.class);
	/** Un travail terminé reste lisible ce temps-là, puis il est oublié. */
	static final Duration CONSERVATION = Duration.ofMinutes(10);

	private final AnalyseService analyses;
	private final Map<UUID, Travail> travaux = new ConcurrentHashMap<>();
	private final ExecutorService executeur = Executors.newFixedThreadPool(4);

	TravauxAnalyse(AnalyseService analyses) {
		this.analyses = analyses;
	}

	UUID lancer(Long candidat, DemandeAnalyse demande) {
		oublierLesAnciens();
		UUID id = UUID.randomUUID();
		travaux.put(id, new Travail(candidat, Etat.enCours(), null));
		executeur.execute(() -> travaux.put(id, new Travail(candidat, executer(candidat, demande), Instant.now())));
		return id;
	}

	/** L'état d'un travail du candidat ; 404 s'il n'existe pas, s'il est oublié ou s'il appartient à un autre candidat. */
	Etat lire(Long candidat, UUID id) {
		Travail travail = travaux.get(id);
		if (travail == null || !travail.candidat().equals(candidat)) {
			throw new ApiException(HttpStatus.NOT_FOUND, "Cette analyse n'existe plus. Relancez-la.");
		}
		return travail.etat();
	}

	private Etat executer(Long candidat, DemandeAnalyse demande) {
		try {
			return Etat.termine(analyses.creer(candidat, demande).id());
		} catch (ApiException erreur) {
			return Etat.echec(erreur.getStatut().value(), erreur.getMessage());
		} catch (ResponseStatusException erreur) {
			return Etat.echec(erreur.getStatusCode().value(), erreur.getReason());
		} catch (RuntimeException erreur) {
			LOG.error("Analyse en arrière-plan impossible", erreur);
			return Etat.echec(500, "L'analyse n'a pas pu aboutir. Réessayez dans un instant.");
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

	private record Travail(Long candidat, Etat etat, Instant fin) {
	}

	/** EN_COURS, puis TERMINE (avec l'identifiant du rapport) ou ECHEC (avec le statut HTTP et le message à afficher). */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Etat(String etat, Long analyseId, Integer statut, String detail) {

		static Etat enCours() {
			return new Etat("EN_COURS", null, null, null);
		}

		static Etat termine(Long analyseId) {
			return new Etat("TERMINE", analyseId, null, null);
		}

		static Etat echec(int statut, String detail) {
			return new Etat("ECHEC", null, statut, detail);
		}
	}
}
