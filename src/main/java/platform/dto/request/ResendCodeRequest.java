package platform.dto.request;

import jakarta.validation.constraints.*;

public record ResendCodeRequest(@NotBlank @Email String email) {}
