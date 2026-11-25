package platform.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.Application;
import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {
    boolean existsByJobIdAndCandidateId(Long jobId, Long candidateId);
    Optional<Application> findByIdAndCandidateId(Long id, Long candidateId);
    Optional<Application> findByJobIdAndCandidateId(Long jobId, Long candidateId);
    List<Application> findByCandidateIdOrderByAppliedAtDesc(Long candidateId);
    Optional<Application> findByIdAndJobCompanyId(Long id, Long companyId);   // côté recruteur (phase 5)

    /** SELECT … FOR UPDATE : sérialise les soumissions d'évaluations (score global, 7.3). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.id = :id")
    Optional<Application> lockById(@Param("id") Long id);
    long countByJobId(Long jobId);
    List<Application> findByJobIdOrderByAppliedAtDesc(Long jobId, Pageable pageable);
    long countByCandidateIdAndAppliedAtAfter(Long candidateId, LocalDateTime since);
    boolean existsByStageId(Long stageId);
    Page<Application> findByCandidateId(Long candidateId, Pageable pageable);
    Page<Application> findByCandidateIdAndStatus(Long candidateId, ApplicationStatus status, Pageable pageable);
    @Query("""
        select distinct t from Application a join a.tags t
         where a.job.company.id = :companyId
         order by t
        """)
    List<String> findTagsUsedByCompany(@Param("companyId") Long companyId);
    @Query("select a.job.id from Application a where a.candidate.id = :candidateId")
    List<Long> findJobIdsByCandidateId(@Param("candidateId") Long candidateId);
    @Query("select a.job.id from Application a where a.candidate.id = :candidateId and a.job.id in :jobIds")
    List<Long> findAppliedJobIds(@Param("candidateId") Long candidateId, @Param("jobIds") Collection<Long> jobIds);
}