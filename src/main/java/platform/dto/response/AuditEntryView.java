package platform.dto.response;

import platform.enums.AuditAction;

import java.time.LocalDateTime;

/** Entrée du journal d'audit vue par le super administrateur. */
public record AuditEntryView(Long id, LocalDateTime occurredAt, Long actorId, String actorEmail, String actorRole,
                             AuditAction action, String actionLabel, String targetType, Long targetId, Long companyId,
                             String detail) {}
