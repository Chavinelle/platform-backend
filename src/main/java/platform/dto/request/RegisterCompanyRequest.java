package platform.dto.request;

import jakarta.validation.constraints.*;

public record RegisterCompanyRequest(
        @NotBlank(message = "Le nom de l'entreprise est obligatoire") String companyName,
        String sector,
        String size,
        String country,
        String website,
        @NotBlank(message = "Le prénom du responsable est obligatoire") String firstName,
        @NotBlank(message = "Le nom du responsable est obligatoire") String lastName,
        @NotBlank @Email(message = "Format d'e-mail invalide") String email,
        @NotBlank
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$",
                message = "8 caractères minimum, avec au moins une lettre et un chiffre")
        String password,
        @AssertTrue(message = "Acceptez les conditions d'utilisation et la politique de confidentialité") boolean acceptTerms
) {}
