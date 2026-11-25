package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import platform.enums.InterviewOpinion;

public record InterviewReportRequest(
        @NotNull(message = "Donnez votre avis") InterviewOpinion opinion,
        @NotBlank(message = "Le compte rendu est vide")
        @Size(max = 5000, message = "Compte rendu trop long (5000 caractères maximum)") String content) {}
