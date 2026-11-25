package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.JobAlert;

import java.util.List;
import java.util.Optional;

public interface JobAlertRepository extends JpaRepository<JobAlert, Long> {
    List<JobAlert> findByCandidateIdOrderByCreatedAtDesc(Long candidateId);
    Optional<JobAlert> findByIdAndCandidateId(Long id, Long candidateId);
}