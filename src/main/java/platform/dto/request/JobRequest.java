package platform.dto.request;

import jakarta.validation.constraints.*;
import platform.enums.ContractType;
import platform.enums.ExperienceLevel;
import platform.enums.RemotePolicy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record JobRequest(
        @NotBlank(message = "Le titre est obligatoire")
        @Size(max = 150, message = "Le titre est trop long") String title,
        Long departmentId,
        @Size(max = 10000, message = "La description est trop longue") String description,
        @Size(max = 10000, message = "Les missions sont trop longues") String missions,
        @Size(max = 10000, message = "Le profil recherché est trop long") String requiredProfile,
        @Size(max = 5000, message = "Les avantages sont trop longs") String benefits,
        ContractType contractType,
        ExperienceLevel experienceLevel,
        @Size(max = 100, message = "La ville est trop longue") String city,
        @Size(max = 100, message = "Le pays est trop long") String country,
        RemotePolicy remotePolicy,
        @PositiveOrZero(message = "Le salaire minimum doit être positif")
        @Digits(integer = 10, fraction = 2, message = "Montant invalide") BigDecimal salaryMin,
        @PositiveOrZero(message = "Le salaire maximum doit être positif")
        @Digits(integer = 10, fraction = 2, message = "Montant invalide") BigDecimal salaryMax,
        @Pattern(regexp = "^$|^[A-Z]{3}$", message = "Devise invalide (code à 3 lettres, ex. XOF)") String salaryCurrency,
        @Min(value = 1, message = "Au moins un poste") @Max(value = 1000, message = "Nombre de postes trop élevé") Integer positionsCount,
        @FutureOrPresent(message = "La date limite ne peut pas être dans le passé") LocalDate deadline,
        LocalDateTime publishAt,
        @Size(max = 30, message = "30 compétences maximum") List<@NotBlank @Size(max = 100) String> skills,
        Long managerId,
        @Size(max = 10, message = "10 évaluateurs maximum") List<Long> evaluatorIds) {}