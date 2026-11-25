package platform.dto.response;

import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;

public record ApplicationSummaryResponse(
        Long id, Long jobId, String jobTitle, String companyName,
        ApplicationStatus status, String stageName, LocalDateTime appliedAt) {}