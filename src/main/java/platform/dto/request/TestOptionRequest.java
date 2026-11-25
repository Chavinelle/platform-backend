package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TestOptionRequest(
        @NotBlank(message = "Chaque choix doit avoir un libellé")
        @Size(max = 500, message = "Choix trop long (500 caractères maximum)") String label,
        boolean correct) {}
