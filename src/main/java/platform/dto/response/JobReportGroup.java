package platform.dto.response;

import platform.enums.JobReportReason;
import platform.enums.JobReportStatus;
import platform.enums.JobStatus;

import java.time.LocalDateTime;
import java.util.List;

/** Signalements regroupés par offre, pour la modération. */
public record JobReportGroup(
        Long jobId, String jobTitle, Long companyId, String companyName, JobStatus jobStatus,
        LocalDateTime moderatedAt, String moderationReason, long openCount, List<Report> reports) {

    /** {@code reporterKnown} : signalé par un utilisateur connecté (son identité n'est pas exposée). */
    public record Report(Long id, JobReportReason reason, String comment, JobReportStatus status,
                         boolean reporterKnown, LocalDateTime createdAt) {}
}
