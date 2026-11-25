package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TagsRequest(
        @NotNull(message = "La liste d'étiquettes est obligatoire")
        @Size(max = 10, message = "10 étiquettes maximum")
        List<@NotBlank(message = "Étiquette vide") @Size(max = 30, message = "Étiquette trop longue (30 caractères maximum)") String> tags) {}
