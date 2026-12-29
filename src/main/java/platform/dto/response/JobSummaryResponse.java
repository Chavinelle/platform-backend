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
        LocalDateTime moderatedAt, String moderationReason,
        /** Le membre connecté peut ouvrir les candidatures (faux pour un manager non assigné à l'offre). */
        boolean applicationsVisible,
        /** Le membre suit l'offre (« Suivre cette offre »). */
        boolean following,
        /** Prévenu d'office des événements de l'offre (créateur, manager désigné, administrateur). */
        boolean autoNotified) {}