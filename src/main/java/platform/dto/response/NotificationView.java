package platform.dto.response;

import platform.enums.NotificationType;

import java.time.LocalDateTime;

/** Notification affichée dans la cloche ; {@code link} : chemin du frontend (peut être null). */
public record NotificationView(Long id, NotificationType type, String title, String body, String link,
                               boolean read, LocalDateTime createdAt) {}
