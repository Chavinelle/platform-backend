package platform.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ApplyRequest(
        Long cvDocumentId,                  // vide : le CV par défaut du profil
        Long coverLetterDocumentId,
        @Size(max = 5000, message = "La lettre est trop longue (5000 caractères maximum)") String coverLetter,
        @Size(max = 10, message = "10 réponses maximum") List<@Valid AnswerRequest> answers,
        boolean consent) {}