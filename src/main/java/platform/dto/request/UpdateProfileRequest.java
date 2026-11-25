package platform.dto.request;

import jakarta.validation.constraints.*;
import platform.enums.ContractType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateProfileRequest(
        @NotBlank(message = "Le prénom est obligatoire")
        @Size(max = 100, message = "Le prénom est trop long") String firstName,

        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Le nom est trop long") String lastName,

        @Pattern(regexp = "^$|^[+0-9 ().-]{6,30}$", message = "Numéro de téléphone invalide")
        String phone,

        @Size(max = 100, message = "La ville est trop longue") String city,
        @Size(max = 100, message = "Le pays est trop long") String country,
        @Size(max = 150, message = "Le titre est trop long (150 caractères maximum)") String headline,
        @Size(max = 3000, message = "Le résumé est trop long (3000 caractères maximum)") String summary,

        @Past(message = "La date de naissance doit être dans le passé") LocalDate birthDate,

        @Pattern(regexp = "^$|^https?://\\S+$", message = "Lien LinkedIn invalide")
        @Size(max = 255) String linkedinUrl,
        @Pattern(regexp = "^$|^https?://\\S+$", message = "Lien GitHub invalide")
        @Size(max = 255) String githubUrl,
        @Pattern(regexp = "^$|^https?://\\S+$", message = "Lien du portfolio invalide")
        @Size(max = 255) String portfolioUrl,

        ContractType desiredContractType,
        @Size(max = 150, message = "La localisation est trop longue") String desiredLocation,
        boolean mobile,

        @PositiveOrZero(message = "La prétention salariale doit être positive")
        @Digits(integer = 10, fraction = 2, message = "Montant invalide")
        BigDecimal expectedSalary
) {}