package platform.dto.request;

import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record ExperienceRequest(
        @NotBlank(message = "Le poste est obligatoire")
        @Size(max = 150, message = "Texte trop long") String jobTitle,
        @NotBlank(message = "L'entreprise est obligatoire")
        @Size(max = 150, message = "Texte trop long") String companyName,
        @Size(max = 150, message = "Texte trop long") String location,
        @NotNull(message = "La date de début est obligatoire")
        @PastOrPresent(message = "La date de début ne peut pas être dans le futur") LocalDate startDate,
        LocalDate endDate,
        boolean currentJob,
        @Size(max = 3000, message = "La description est trop longue") String description) {}