package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import platform.enums.InterviewStatus;

/** Issue d'un entretien passé : REALISE ou ABSENT. */
public record InterviewOutcomeRequest(
        @NotNull(message = "Version manquante") Long version,
        @NotNull(message = "Indiquez si l'entretien a eu lieu") InterviewStatus outcome) {}
