package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmailTemplateRequest(
        @NotBlank(message = "L'objet est obligatoire")
        @Size(max = 200, message = "Objet trop long (200 caractères maximum)") String subject,
        @NotBlank(message = "Le texte est obligatoire")
        @Size(max = 10000, message = "Texte trop long (10 000 caractères maximum)") String body) {}
