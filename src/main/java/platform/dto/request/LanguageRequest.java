package platform.dto.request;

import jakarta.validation.constraints.*;
import platform.enums.LanguageLevel;

public record LanguageRequest(
        @NotBlank(message = "La langue est obligatoire")
        @Size(max = 80, message = "Texte trop long") String name,
        @NotNull(message = "Le niveau est obligatoire") LanguageLevel level) {}