package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Aperçu d'un message groupé pour une candidature précise. */
public record BulkMessagePreviewRequest(
        @NotNull Long applicationId,
        @NotBlank(message = "Le message est vide")
        @Size(max = 5000, message = "Message trop long (5000 caractères maximum)") String body) {}
