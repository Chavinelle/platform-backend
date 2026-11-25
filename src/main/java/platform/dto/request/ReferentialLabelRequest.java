package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReferentialLabelRequest(
        @NotBlank(message = "Le libellé est obligatoire")
        @Size(max = 100, message = "Libellé trop long (100 caractères maximum)") String label) {}
