package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Annulation par l'entreprise : motif interne (RG7) et message facultatif pour le candidat. */
public record InterviewCancelRequest(
        @NotNull(message = "Version manquante") Long version,
        @NotBlank(message = "Indiquez le motif de l'annulation")
        @Size(max = 1000, message = "Motif trop long (1000 caractères maximum)") String reason,
        @Size(max = 2000, message = "Message trop long (2000 caractères maximum)") String candidateMessage) {}
