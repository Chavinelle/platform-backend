package platform.dto.response;

import java.time.LocalDateTime;
import java.util.List;

/** {@code locked} : le test a déjà été envoyé à un candidat ; il n'est plus modifiable. */
public record OnlineTestResponse(
        Long id, String title, String instructions, int durationMinutes, boolean archived, boolean locked,
        int questionCount, int totalPoints, List<TestQuestionResponse> questions,
        LocalDateTime createdAt, LocalDateTime updatedAt) {}
