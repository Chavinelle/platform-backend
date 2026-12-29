package platform.dto.response;

import platform.enums.ApplicationSource;
import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;

/** Une ligne de la liste « Candidats » : toutes les candidatures de l'entreprise, toutes offres confondues. */
public record CompanyApplicationItem(
        Long id, Long candidateId, String candidateName, String email, String headline,
        String city, String country,
        Long jobId, String jobTitle,
        ApplicationStatus status, String stageName, String stageColor,
        ApplicationSource source, LocalDateTime appliedAt,
        ApplicationDocumentView cv) {}
