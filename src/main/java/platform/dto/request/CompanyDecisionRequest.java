package platform.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.CompanyStatus;

/** Décision sur une entreprise ; le motif est obligatoire pour un refus ou une suspension (vérifié par le service). */
public record CompanyDecisionRequest(
        @NotNull(message = "Choisissez une décision") CompanyStatus status,
        @Size(max = 1000, message = "Motif trop long (1000 caractères maximum)") String reason) {}
