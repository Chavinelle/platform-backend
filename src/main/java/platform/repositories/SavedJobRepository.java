package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.SavedJob;

import java.util.List;
import java.util.Optional;

public interface SavedJobRepository extends JpaRepository<SavedJob, Long> {
    List<SavedJob> findByCandidateIdOrderBySavedAtDesc(Long candidateId);
    Optional<SavedJob> findByCandidateIdAndJobId(Long candidateId, Long jobId);
    boolean existsByCandidateIdAndJobId(Long candidateId, Long jobId);
    long countByCandidateId(Long candidateId);
}