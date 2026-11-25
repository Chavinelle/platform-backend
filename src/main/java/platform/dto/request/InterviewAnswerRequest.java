package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.InterviewResponse;

import java.time.LocalDateTime;

/** Réponse du candidat ; {@code proposedAt} est obligatoire pour AUTRE_CRENEAU. */
public record InterviewAnswerRequest(
        @NotNull(message = "Version manquante") Long version,
        @NotNull(message = "Choisissez une réponse") InterviewResponse response,
        @Size(max = 1000, message = "Commentaire trop long (1000 caractères maximum)") String comment,
        LocalDateTime proposedAt) {}
