package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record SaveQuestionsRequest(
        @NotNull(message = "La liste des questions est obligatoire")
        @Size(max = 10, message = "10 questions maximum")
        List<@Valid QuestionRequest> questions) {}