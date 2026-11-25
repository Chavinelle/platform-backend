package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.InterviewReport;

import java.util.List;
import java.util.Optional;

public interface InterviewReportRepository extends JpaRepository<InterviewReport, Long> {
    List<InterviewReport> findByInterviewIdOrderByCreatedAtAsc(Long interviewId);
    Optional<InterviewReport> findByInterviewIdAndAuthorId(Long interviewId, Long authorId);
}
