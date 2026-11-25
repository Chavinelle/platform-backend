package platform.dto.request;

import jakarta.validation.constraints.*;

public record QuestionOptionRequest(
        @NotBlank(message = "Le libellé de l'option est obligatoire")
        @Size(max = 255, message = "Libellé d'option trop long") String label,
        boolean accepted) {}
