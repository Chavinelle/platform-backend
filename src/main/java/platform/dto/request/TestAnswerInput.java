package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Réponse du candidat : choix cochés (QCM) ou texte (question ouverte, code). */
public record TestAnswerInput(
        @NotNull Long answerId,
        @Size(max = 10) List<Long> selectedOptionIds,
        @Size(max = 20000, message = "Réponse trop longue (20 000 caractères maximum)") String answerText) {}
