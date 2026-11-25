package platform.dto.response;

import platform.enums.TestQuestionType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * {@code usedInTests} : nombre de tests qui contiennent la question.
 * {@code locked} : la question fait partie d'un test déjà envoyé à un candidat ; elle n'est plus modifiable.
 */
public record TestQuestionResponse(
        Long id, TestQuestionType type, String statement, int points, String category, boolean archived,
        long usedInTests, boolean locked, List<TestOptionResponse> options,
        LocalDateTime createdAt, LocalDateTime updatedAt) {}
