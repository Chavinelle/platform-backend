package platform.dto.request;

import jakarta.validation.constraints.*;

public record UpdateCompanyRequest(
        @NotBlank(message = "Le nom de l'entreprise est obligatoire")
        @Size(max = 150, message = "Le nom est trop long") String name,
        @Size(max = 100, message = "Le secteur est trop long") String sector,
        @Size(max = 50, message = "La taille est trop longue") String size,
        @Size(max = 100, message = "Le pays est trop long") String country,
        @Size(max = 100, message = "La ville est trop longue") String city,

        @Pattern(regexp = "^$|^https?://\\S+$", message = "Site web invalide")
        @Size(max = 255) String website,

        @Size(max = 5000, message = "La description est trop longue (5000 caractères maximum)") String description,
        @Size(max = 3000, message = "Les valeurs sont trop longues (3000 caractères maximum)") String coreValues,

        @Pattern(regexp = "^$|^https?://\\S+$", message = "Lien LinkedIn invalide")
        @Size(max = 255) String linkedinUrl,
        @Pattern(regexp = "^$|^https?://\\S+$", message = "Lien Facebook invalide")
        @Size(max = 255) String facebookUrl,
        @Pattern(regexp = "^$|^https?://\\S+$", message = "Lien X invalide")
        @Size(max = 255) String xUrl
) {}