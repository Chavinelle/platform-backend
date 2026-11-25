package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AnswerRequest(
        @NotNull(message = "L'identifiant de la question est obligatoire") Long questionId,
        @Size(max = 2000, message = "Réponse trop longue (2000 caractères maximum)") String text,
        @Size(max = 10, message = "10 options maximum") List<Long> optionIds) {}