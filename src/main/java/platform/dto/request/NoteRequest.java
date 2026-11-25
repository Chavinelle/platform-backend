package platform.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record NoteRequest(
        @NotBlank(message = "La note est vide")
        @Size(max = 4000, message = "Note trop longue (4000 caractères maximum)") String content,
        @Size(max = 20, message = "20 mentions maximum") List<Long> mentionIds) {}
