package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Requêtes du vivier de talents (10.6). */
public final class TalentPoolRequests {

    private TalentPoolRequests() {}

    /** Ajout depuis une candidature de l'entreprise. */
    public record Add(
            @NotNull(message = "Candidature manquante") Long applicationId,
            @Size(max = 2000, message = "Note trop longue (2000 caractères maximum)") String note,
            @Size(max = 10, message = "10 étiquettes maximum") List<@NotBlank @Size(max = 50, message = "Étiquette trop longue") String> tags) {}

    public record Update(
            @Size(max = 2000, message = "Note trop longue (2000 caractères maximum)") String note,
            @Size(max = 10, message = "10 étiquettes maximum") List<@NotBlank @Size(max = 50, message = "Étiquette trop longue") String> tags) {}

    public record ListName(
            @NotBlank(message = "Le nom de la liste est obligatoire")
            @Size(max = 100, message = "Nom trop long (100 caractères maximum)") String name) {}

    public record Propose(@NotNull(message = "Choisissez une offre") Long jobId) {}
}
