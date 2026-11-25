package platform.dto.request;

import jakarta.validation.constraints.*;

public record DepartmentRequest(
        @NotBlank(message = "Le nom du service est obligatoire")
        @Size(max = 100, message = "Le nom est trop long") String name) {}