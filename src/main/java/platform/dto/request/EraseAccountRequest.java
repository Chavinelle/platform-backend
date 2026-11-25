package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Suppression de son compte par le candidat (11.8) : mot de passe et saisie de « SUPPRIMER ». */
public record EraseAccountRequest(
        @NotBlank(message = "Le mot de passe est obligatoire") @Size(max = 200) String password,
        @NotBlank(message = "Saisissez « SUPPRIMER » pour confirmer") @Size(max = 20) String confirmation) {}
