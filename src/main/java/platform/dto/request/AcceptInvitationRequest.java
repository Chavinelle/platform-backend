package platform.dto.request;

import jakarta.validation.constraints.*;

public record AcceptInvitationRequest(
        @NotBlank(message = "Le jeton est obligatoire") String token,
        @NotBlank(message = "Le prénom est obligatoire") @Size(max = 100) String firstName,
        @NotBlank(message = "Le nom est obligatoire") @Size(max = 100) String lastName,
        @NotBlank(message = "Le mot de passe est obligatoire")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$",
                message = "8 caractères minimum, avec au moins une lettre et un chiffre")
        String password) {}