package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record SavePipelineRequest(
        @NotNull(message = "La liste des étapes est obligatoire")
        @Size(min = 3, max = 15, message = "Un pipeline contient entre 3 et 15 étapes")
        List<@Valid StageRequest> stages) {}