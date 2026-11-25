package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.InterviewOpinion;

import java.util.List;

/** Brouillon (tout est facultatif) ou soumission (tout est obligatoire). */
public record EvaluationSaveRequest(
        @NotNull(message = "Version manquante") Long version,
        InterviewOpinion opinion,
        @Size(max = 4000, message = "Commentaire trop long (4000 caractères maximum)") String comment,
        @NotNull(message = "Notes manquantes")
        @Size(max = 12, message = "12 critères maximum") List<@Valid EvaluationScoreInput> scores) {}
