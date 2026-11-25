package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.NotificationType;

import java.util.List;

public record NotificationPreferencesRequest(@NotNull @Size(max = 50) List<@Valid Item> preferences) {

    /** {@code email} est ignoré si l'e-mail de ce type n'est pas facultatif. */
    public record Item(@NotNull NotificationType type, boolean inApp, boolean email) {}
}
