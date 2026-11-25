package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.JobReportReason;

public record JobReportRequest(
        @NotNull(message = "Choisissez un motif") JobReportReason reason,
        @Size(max = 2000, message = "Commentaire trop long (2000 caractères maximum)") String comment) {}
