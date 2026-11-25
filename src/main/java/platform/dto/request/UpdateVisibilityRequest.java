package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import platform.enums.ProfileVisibility;

public record UpdateVisibilityRequest(
        @NotNull(message = "La visibilité est obligatoire") ProfileVisibility visibility) {}