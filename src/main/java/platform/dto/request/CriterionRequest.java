package platform.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CriterionRequest(
        @NotBlank(message = "Chaque critère doit avoir un libellé")
        @Size(max = 100, message = "Libellé de critère trop long (100 caractères maximum)") String label,
        @Size(max = 500, message = "Description de critère trop longue (500 caractères maximum)") String description,
        @NotNull(message = "Indiquez le poids de chaque critère")
        @Min(value = 1, message = "Poids minimal : 1")
        @Max(value = 100, message = "Poids maximal : 100") Integer weight) {}
