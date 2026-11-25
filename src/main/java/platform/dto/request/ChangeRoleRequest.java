package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import platform.enums.CompanyRole;

public record ChangeRoleRequest(@NotNull(message = "Le rôle est obligatoire") CompanyRole role) {}