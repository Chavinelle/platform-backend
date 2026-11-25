package platform.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BulkMoveRequest(
        @NotEmpty(message = "Sélectionnez au moins une candidature")
        @Size(max = 100, message = "100 candidatures maximum à la fois") List<@NotNull Long> applicationIds,
        @NotNull(message = "L'étape de destination est obligatoire") Long stageId,
        @Size(max = 1000, message = "Motif trop long (1000 caractères maximum)") String reason,
        Boolean notifyCandidate,
        @Size(max = 3000, message = "Message trop long (3000 caractères maximum)") String candidateMessage) {}
