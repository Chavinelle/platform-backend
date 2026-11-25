package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MessageRequest(
        @NotBlank(message = "Le message est vide")
        @Size(max = 5000, message = "Message trop long (5000 caractères maximum)") String body) {}
