package platform.dto.request;

import jakarta.validation.constraints.*;

public record ForgotPasswordRequest(
        @NotBlank(message = "L'e-mail est obligatoire")
        @Email(message = "Format d'e-mail invalide") String email
) {}