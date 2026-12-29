package platform.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Changement de l'équipe d'un entretien, sans toucher au créneau ni au candidat. */
public record InterviewParticipantsRequest(
        @NotNull(message = "Version manquante") Long version,
        @NotEmpty(message = "Gardez au moins un participant")
        @Size(max = 10, message = "10 participants maximum") List<Long> participantIds) {}
