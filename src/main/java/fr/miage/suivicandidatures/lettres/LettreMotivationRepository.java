package fr.miage.suivicandidatures.lettres;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface LettreMotivationRepository extends JpaRepository<LettreMotivation, Long> {

	Optional<LettreMotivation> findByCandidatureId(Long candidatureId);

	List<LettreMotivation> findAllByCandidatureIdInOrderByDateModificationDesc(Collection<Long> candidatureIds);
}
