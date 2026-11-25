package platform.dto.request;

import jakarta.validation.constraints.*;
import platform.enums.SkillLevel;

public record SkillRequest(
        @NotBlank(message = "Le nom de la compétence est obligatoire")
        @Size(max = 100, message = "Texte trop long") String name,
        @NotNull(message = "Le niveau est obligatoire") SkillLevel level) {}