package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Réouverture d'une candidature rejetée : le motif est obligatoire (inscrit à l'historique, RG5). */
public record ReopenRequest(
        @NotBlank(message = "Indiquez pourquoi la candidature est rouverte")
        @Size(max = 1000, message = "Motif trop long (1000 caractères maximum)") String reason) {}
