package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.JobQuestion;

import java.util.List;

public interface JobQuestionRepository extends JpaRepository<JobQuestion, Long> {
    List<JobQuestion> findByJobIdOrderBySortOrderAsc(Long jobId);
    long countByJobId(Long jobId);
}