package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import platform.entities.JobReport;
import platform.enums.JobReportStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface JobReportRepository extends JpaRepository<JobReport, Long> {
    long countByReporterIpHashAndCreatedAtAfter(String ipHash, LocalDateTime after);
    boolean existsByJobIdAndReporterIpHashAndCreatedAtAfter(Long jobId, String ipHash, LocalDateTime after);
    boolean existsByJobIdAndReporterIdAndCreatedAtAfter(Long jobId, Long reporterId, LocalDateTime after);
    List<JobReport> findByJobIdOrderByCreatedAtDesc(Long jobId);
    List<JobReport> findByJobIdAndStatus(Long jobId, JobReportStatus status);

    /** Offres ayant au moins un signalement dans ces statuts, les plus récemment signalées d'abord. */
    @Query("select r.job.id from JobReport r where r.status in :statuses group by r.job.id order by max(r.createdAt) desc")
    List<Long> findJobIdsWithStatus(@Param("statuses") Collection<JobReportStatus> statuses);

    long countByStatus(JobReportStatus status);
}
