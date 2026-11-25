package platform.dto.request;

import jakarta.validation.constraints.*;

public record LoginRequest(
        @NotBlank(message = "L'e-mail est obligatoire") @Email(message = "Format d'e-mail invalide") String email,
        @NotBlank(message = "Le mot de passe est obligatoire") String password
) {}