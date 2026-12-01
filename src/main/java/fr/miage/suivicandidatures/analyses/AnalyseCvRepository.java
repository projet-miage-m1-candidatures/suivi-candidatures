package fr.miage.suivicandidatures.analyses;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface AnalyseCvRepository extends JpaRepository<AnalyseCv, Long> {

	Optional<AnalyseCv> findByIdAndUtilisateurId(Long id, Long utilisateurId);

	List<LigneResume> findAllByUtilisateurIdOrderByDateCreationDescIdDesc(Long utilisateurId);

	@Modifying
	@Transactional
	@Query("delete from AnalyseCv a where a.id = :id and a.utilisateurId = :utilisateurId")
	int supprimer(Long id, Long utilisateurId);

	@Query(value = "select id from cv where id = :id for key share", nativeQuery = true)
	Optional<Long> verrouillerCv(Long id);

	@Query(value = "select id from offre where id = :id for key share", nativeQuery = true)
	Optional<Long> verrouillerOffre(Long id);

	@Transactional
	default AnalyseCv enregistrer(AnalyseCv analyse) {
		// Une source peut avoir été supprimée pendant l'appel IA. Le verrou couvre seulement l'insertion.
		Long cvId = verrouillerCv(analyse.cvId()).orElse(null);
		Long offreId = analyse.offreId() == null ? null : verrouillerOffre(analyse.offreId()).orElse(null);
		analyse.lierSources(cvId, offreId);
		return save(analyse);
	}

	interface LigneResume {
		Long getId();
		Instant getDateCreation();
		short getScore();
		Long getCvId();
		String getCvTitre();
		Long getOffreId();
		String getOffreIntitule();
		String getOffreEntreprise();
	}
}
