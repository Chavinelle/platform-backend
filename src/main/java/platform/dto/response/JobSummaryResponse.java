package platform.dto.response;

import platform.enums.ContractType;
import platform.enums.JobStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record JobSummaryResponse(
        Long id, String title, String departmentName, ContractType contractType,
        String city, String country, JobStatus status, LocalDate deadline,
        LocalDateTime publishedAt, boolean scheduled, int viewsCount,
        String createdByName, LocalDateTime updatedAt,
        boolean editable, List<JobStatus> allowedTransitions,
        LocalDateTime moderatedAt, String moderationReason) {}