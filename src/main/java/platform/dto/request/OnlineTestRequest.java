package platform.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** {@code questionIds} : questions de la banque, dans l'ordre du test. */
public record OnlineTestRequest(
        @NotBlank(message = "Le titre du test est obligatoire")
        @Size(max = 150, message = "Titre trop long (150 caractères maximum)") String title,
        @Size(max = 5000, message = "Consignes trop longues (5000 caractères maximum)") String instructions,
        @NotNull(message = "Indiquez la durée du test")
        @Min(value = 5, message = "Durée minimale : 5 minutes")
        @Max(value = 240, message = "Durée maximale : 240 minutes") Integer durationMinutes,
        @NotEmpty(message = "Ajoutez au moins une question")
        @Size(max = 50, message = "50 questions maximum") List<@NotNull Long> questionIds) {}
