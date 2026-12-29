package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.RecommendationVerdict;

public record RecommendationRequest(
        @NotNull(message = "Choisissez « retenir » ou « ne pas retenir »") RecommendationVerdict verdict,
        @Size(max = 1000, message = "Commentaire trop long (1000 caractères maximum)") String comment) {}
