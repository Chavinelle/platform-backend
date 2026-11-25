package platform.dto.request;

import jakarta.validation.constraints.*;

public record VerifyEmailRequest(
        @NotBlank @Email String email,
        @NotBlank @Pattern(regexp = "^\\d{6}$", message = "Le code doit contenir 6 chiffres") String code
) {}