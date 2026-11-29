package fr.miage.suivicandidatures.offres;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface TriOffreRepository extends JpaRepository<TriOffre, Long> {

    Optional<TriOffre> findByUtilisateurIdAndOffreId(Long utilisateurId, Long offreId);

    List<TriOffre> findByUtilisateurIdAndChoixOrderByDateChoixDesc(Long utilisateurId, ChoixTri choix);

    /** Les identifiants des offres déjà triées (gardées ou passées) par ce candidat. */
    @Query("select t.offre.id from TriOffre t where t.utilisateurId = :utilisateurId")
    Set<Long> findOffresTriees(@Param("utilisateurId") Long utilisateurId);
}
