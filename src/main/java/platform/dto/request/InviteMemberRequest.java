package platform.dto.request;

import jakarta.validation.constraints.*;
import platform.enums.CompanyRole;

public record InviteMemberRequest(
        @NotBlank(message = "L'e-mail est obligatoire")
        @Email(message = "Format d'e-mail invalide")
        @Size(max = 255) String email,
        @NotNull(message = "Le rôle est obligatoire") CompanyRole role) {}