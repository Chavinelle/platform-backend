package platform.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.ApplicationSource;

/** Candidat ajouté par le recruteur (cooptation, candidature papier, réseaux sociaux…). */
public record ManualApplicationRequest(
        @NotBlank(message = "Le prénom est obligatoire")
        @Size(max = 100, message = "Prénom trop long (100 caractères maximum)") String firstName,
        @NotBlank(message = "Le nom est obligatoire")
        @Size(max = 100, message = "Nom trop long (100 caractères maximum)") String lastName,
        @NotBlank(message = "L'adresse e-mail est obligatoire")
        @Email(message = "Adresse e-mail invalide")
        @Size(max = 255, message = "Adresse e-mail trop longue") String email,
        @Size(max = 30, message = "Téléphone trop long (30 caractères maximum)") String phone,
        @Size(max = 100, message = "Ville trop longue (100 caractères maximum)") String city,
        @Size(max = 100, message = "Pays trop long (100 caractères maximum)") String country,
        @Size(max = 150, message = "Titre trop long (150 caractères maximum)") String headline,
        @NotNull(message = "Indiquez l'origine de la candidature") ApplicationSource source,
        @Size(max = 150, message = "Nom du coopteur trop long (150 caractères maximum)") String referredBy,
        @Size(max = 4000, message = "Commentaire trop long (4000 caractères maximum)") String comment,
        @AssertTrue(message = "Confirmez que le candidat a accepté le traitement de ses données") boolean consent) {}
