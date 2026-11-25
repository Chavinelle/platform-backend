package platform.dto.response;

import platform.enums.NotificationType;

/**
 * Préférence pour un type de notification. {@code emailMode} : FACULTATIF (case modifiable),
 * TOUJOURS (e-mail indispensable, case verrouillée) ou AUCUN (pas d'e-mail pour cet événement).
 */
public record NotificationPreferenceView(NotificationType type, String label, boolean inApp, boolean email,
                                         NotificationType.EmailMode emailMode) {}
