package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Même message pour plusieurs candidatures d'une offre ; {prenom}, {nom}, {poste}, {entreprise} remplacés pour chacun. */
public record BulkMessageRequest(
        @NotEmpty(message = "Sélectionnez au moins un candidat")
        @Size(max = 50, message = "50 candidats maximum par envoi") List<@NotNull Long> applicationIds,
        @NotBlank(message = "Le message est vide")
        @Size(max = 5000, message = "Message trop long (5000 caractères maximum)") String body) {}
