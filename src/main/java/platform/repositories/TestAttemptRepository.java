package platform.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.TestAttempt;
import platform.enums.TestAttemptStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface TestAttemptRepository extends JpaRepository<TestAttempt, Long> {
    List<TestAttempt> findByApplicationIdOrderByCreatedAtDesc(Long applicationId);
    Optional<TestAttempt> findByIdAndApplicationId(Long id, Long applicationId);
    Optional<TestAttempt> findByTokenHash(String tokenHash);
    boolean existsByTestId(Long testId);
    List<TestAttempt> findByApplicationCandidateIdAndStatusInOrderByDeadlineAsc(Long candidateId, Collection<TestAttemptStatus> statuses);
    boolean existsByTestIdAndApplicationIdAndStatusIn(Long testId, Long applicationId, Collection<TestAttemptStatus> statuses);

    /**
     * Passage verrouillé jusqu'à la fin de la transaction : sauvegarde d'une réponse, remise
     * et clôture automatique passent l'une après l'autre (pas de réponse acceptée après la remise).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from TestAttempt a where a.tokenHash = :tokenHash")
    Optional<TestAttempt> lockByTokenHash(@Param("tokenHash") String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from TestAttempt a where a.id = :id")
    Optional<TestAttempt> lockById(@Param("id") Long id);

    /** Passages envoyés dont la date limite pour commencer est dépassée. */
    @Query("select a.id from TestAttempt a where a.status = platform.enums.TestAttemptStatus.ENVOYE and a.deadline < :now")
    List<Long> findExpiredIds(@Param("now") LocalDateTime now);

    /** Passages commencés dont le temps est écoulé. */
    @Query("select a.id from TestAttempt a where a.status = platform.enums.TestAttemptStatus.COMMENCE and a.mustFinishBy < :limit")
    List<Long> findOverdueIds(@Param("limit") LocalDateTime limit);

    /** Tests de l'entreprise déjà envoyés à au moins un candidat. */
    @Query("select distinct a.test.id from TestAttempt a where a.test.company.id = :companyId")
    Set<Long> findSentTestIds(@Param("companyId") Long companyId);

    /** Questions de l'entreprise qui font partie d'un test déjà envoyé. */
    @Query("select distinct q.id from TestAttempt a join a.test t join t.questions q where t.company.id = :companyId")
    Set<Long> findLockedQuestionIds(@Param("companyId") Long companyId);

    @Query("select count(a) > 0 from TestAttempt a join a.test t join t.questions q where q.id = :questionId")
    boolean existsForQuestion(@Param("questionId") Long questionId);
}
