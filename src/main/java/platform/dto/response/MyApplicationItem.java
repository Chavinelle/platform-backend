package platform.dto.response;

import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;

public record MyApplicationItem(
        Long id, Long jobId, String jobTitle,
        Long companyId, String companyName, boolean companyHasLogo,
        String city, String country,
        ApplicationStatus status, String stageName,
        LocalDateTime appliedAt, LocalDateTime updatedAt,
        boolean jobAvailable, boolean canWithdraw) {}