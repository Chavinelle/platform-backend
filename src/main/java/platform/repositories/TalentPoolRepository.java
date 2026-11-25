package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.TalentPoolEntry;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TalentPoolRepository extends JpaRepository<TalentPoolEntry, Long>, JpaSpecificationExecutor<TalentPoolEntry> {
    Optional<TalentPoolEntry> findByIdAndCompanyId(Long id, Long companyId);
    Optional<TalentPoolEntry> findByCompanyIdAndCandidateId(Long companyId, Long candidateId);
    List<TalentPoolEntry> findByCandidateIdOrderByAddedAtDesc(Long candidateId);

    /** Entrées expirées (24 mois sans activité). */
    @Query("select e.id from TalentPoolEntry e where e.expiresAt < :now")
    List<Long> findExpiredIds(@Param("now") LocalDateTime now);

    /** Étiquettes déjà utilisées dans le vivier de l'entreprise (suggestions). */
    @Query("select distinct t from TalentPoolEntry e join e.tags t where e.company.id = :companyId order by t")
    List<String> findTags(@Param("companyId") Long companyId);
}
