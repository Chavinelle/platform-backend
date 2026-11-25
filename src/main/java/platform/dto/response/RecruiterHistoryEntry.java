package platform.dto.response;

import platform.enums.ApplicationStatus;

import java.time.LocalDateTime;

/** Historique complet (RG5) : contrairement à la vue candidat, le motif interne et l'auteur sont visibles. */
public record RecruiterHistoryEntry(
        LocalDateTime date,
        String fromStageName, String toStageName,
        ApplicationStatus fromStatus, ApplicationStatus toStatus,
        String authorName, String reason, String candidateMessage) {}
