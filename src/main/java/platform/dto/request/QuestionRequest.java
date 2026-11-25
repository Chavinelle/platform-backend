package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import platform.enums.QuestionType;

import java.util.List;

public record QuestionRequest(
        Long id,                                    // renseigné pour conserver une question existante
        @NotBlank(message = "L'intitulé de la question est obligatoire")
        @Size(max = 500, message = "Intitulé trop long (500 caractères maximum)") String label,
        @NotNull(message = "Le type de question est obligatoire") QuestionType type,
        boolean required,
        boolean knockout,
        @Pattern(regexp = "^(OUI|NON)?$", message = "La réponse attendue doit être OUI ou NON") String expectedAnswer,
        @Size(max = 10, message = "10 options maximum") List<@Valid QuestionOptionRequest> options) {}