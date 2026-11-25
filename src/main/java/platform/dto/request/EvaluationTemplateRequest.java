package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record EvaluationTemplateRequest(
        @NotBlank(message = "Le nom de la grille est obligatoire")
        @Size(max = 100, message = "Nom trop long (100 caractères maximum)") String name,
        @Size(max = 1000, message = "Description trop longue (1000 caractères maximum)") String description,
        @NotEmpty(message = "Ajoutez au moins un critère")
        @Size(max = 12, message = "12 critères maximum") List<@Valid CriterionRequest> criteria) {}
