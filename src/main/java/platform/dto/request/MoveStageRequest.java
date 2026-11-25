package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MoveStageRequest(
        @NotNull(message = "L'étape de destination est obligatoire") Long stageId,
        Long expectedStageId,                        // étape affichée à l'écran : détecte un déplacement concurrent
        @Size(max = 1000, message = "Motif trop long (1000 caractères maximum)") String reason,
        Boolean notifyCandidate,                     // rejet : prévenir le candidat (oui par défaut)
        @Size(max = 3000, message = "Message trop long (3000 caractères maximum)") String candidateMessage) {}
