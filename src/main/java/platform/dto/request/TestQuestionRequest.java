package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.TestQuestionType;

import java.util.List;

/** Les choix ne servent qu'aux QCM ; ils sont ignorés pour une question ouverte ou un exercice de code. */
public record TestQuestionRequest(
        @NotNull(message = "Choisissez le type de question") TestQuestionType type,
        @NotBlank(message = "L'énoncé est obligatoire")
        @Size(max = 5000, message = "Énoncé trop long (5000 caractères maximum)") String statement,
        @NotNull(message = "Indiquez le nombre de points")
        @Min(value = 1, message = "1 point minimum")
        @Max(value = 100, message = "100 points maximum") Integer points,
        @Size(max = 50, message = "Catégorie trop longue (50 caractères maximum)") String category,
        @Size(max = 10, message = "10 choix maximum") List<@Valid TestOptionRequest> options) {}
