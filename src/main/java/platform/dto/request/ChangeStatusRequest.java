package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import platform.enums.JobStatus;

public record ChangeStatusRequest(@NotNull(message = "Le statut est obligatoire") JobStatus status) {}