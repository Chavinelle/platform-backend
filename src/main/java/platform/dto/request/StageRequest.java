package platform.dto.request;

import jakarta.validation.constraints.*;

public record StageRequest(
        Long id,                                     // renseigné pour conserver une étape existante
        @NotBlank(message = "Le nom de l'étape est obligatoire")
        @Size(max = 100, message = "Nom d'étape trop long") String name,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Couleur invalide (format #RRGGBB)") String color) {}