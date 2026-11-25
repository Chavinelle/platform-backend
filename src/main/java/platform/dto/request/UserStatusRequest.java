package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.UserStatus;

/** ACTIF (réactiver), SUSPENDU (temporaire) ou DESACTIVE (fermeture du compte). */
public record UserStatusRequest(
        @NotNull(message = "Choisissez un statut") UserStatus status,
        @Size(max = 1000, message = "Motif trop long (1000 caractères maximum)") String reason) {}
