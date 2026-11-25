package platform.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EvaluationScoreInput(
        @NotNull(message = "Critère manquant") Long scoreId,
        @Min(value = 1, message = "Note minimale : 1")
        @Max(value = 5, message = "Note maximale : 5") Integer score,
        @Size(max = 1000, message = "Commentaire de critère trop long (1000 caractères maximum)") String comment) {}
