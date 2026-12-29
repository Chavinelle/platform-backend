package platform.dto.response;

import platform.enums.ContractType;
import platform.enums.ExperienceLevel;
import platform.enums.JobStatus;
import platform.enums.RemotePolicy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record JobDetailResponse(
        Long id, String title, Long departmentId, String departmentName,
        String description, String missions, String requiredProfile, String benefits,
        ContractType contractType, ExperienceLevel experienceLevel,
        String city, String country, RemotePolicy remotePolicy,
        BigDecimal salaryMin, BigDecimal salaryMax, String salaryCurrency,
        int positionsCount, LocalDate deadline, LocalDateTime publishAt,
        JobStatus status, LocalDateTime publishedAt, boolean scheduled, LocalDateTime closedAt,
        int viewsCount, List<String> skills, PersonRef manager, List<PersonRef> evaluators,
        String createdByName, LocalDateTime createdAt, LocalDateTime updatedAt,
        boolean editable, List<JobStatus> allowedTransitions,
        LocalDateTime moderatedAt, String moderationReason,
        boolean following, boolean autoNotified,
        /* fait partie de l'équipe de recrutement (ou administrateur) : peut agir sur l'offre et ses candidatures */
        boolean onTeam) {}