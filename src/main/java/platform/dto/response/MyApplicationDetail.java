package platform.dto.response;

import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;
import java.util.List;

public record MyApplicationDetail(
        Long id, Long jobId, String jobTitle,
        Long companyId, String companyName, boolean companyHasLogo,
        String city, String country, boolean jobAvailable,
        ApplicationStatus status, String stageName,
        LocalDateTime appliedAt, LocalDateTime updatedAt, boolean canWithdraw,
        String coverLetter,
        List<ApplicationAnswerView> answers,
        List<ApplicationDocumentView> documents,
        List<HistoryEntryView> history) {}