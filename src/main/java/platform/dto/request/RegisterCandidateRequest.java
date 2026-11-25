package platform.dto.request;

import jakarta.validation.constraints.*;

public record RegisterCandidateRequest(
        @NotBlank(message = "Le prénom est obligatoire") String firstName,
        @NotBlank(message = "Le nom est obligatoire") String lastName,
        @NotBlank(message = "L'e-mail est obligatoire")
        @Email(message = "Format d'e-mail invalide") String email,
        @NotBlank(message = "Le mot de passe est obligatoire")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$",
                message = "8 caractères minimum, avec au moins une lettre et un chiffre")
        String password,
        @AssertTrue(message = "Acceptez les conditions d'utilisation et la politique de confidentialité") boolean acceptTerms
) {}