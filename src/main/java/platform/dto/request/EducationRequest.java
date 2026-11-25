package platform.dto.request;

import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record EducationRequest(
        @NotBlank(message = "Le diplôme est obligatoire")
        @Size(max = 150, message = "Texte trop long") String degree,
        @NotBlank(message = "L'établissement est obligatoire")
        @Size(max = 150, message = "Texte trop long") String institution,
        @Size(max = 150, message = "Texte trop long") String fieldOfStudy,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 3000, message = "La description est trop longue") String description) {}