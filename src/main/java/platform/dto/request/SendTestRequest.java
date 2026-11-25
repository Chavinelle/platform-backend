package platform.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {@code deadlineDays} : nombre de jours laissés au candidat pour commencer le test. */
public record SendTestRequest(
        @NotNull(message = "Choisissez un test") Long testId,
        @NotNull(message = "Indiquez le délai")
        @Min(value = 1, message = "Délai minimal : 1 jour")
        @Max(value = 30, message = "Délai maximal : 30 jours") Integer deadlineDays,
        @Size(max = 2000, message = "Message trop long (2000 caractères maximum)") String message) {}
