package platform.dto.response;

import platform.enums.TestAttemptStatus;
import platform.enums.TestQuestionType;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Test vu par le candidat (lien unique). Les bonnes réponses, les points obtenus et les commentaires
 * des correcteurs n'y figurent jamais (RG7). Les questions ne sont envoyées qu'une fois le test commencé.
 * {@code remainingSeconds} : temps restant calculé par le serveur (le minuteur du navigateur s'y recale).
 */
public record PublicTestView(
        TestAttemptStatus status, String title, String instructions, String companyName, String jobTitle,
        String candidateFirstName, int durationMinutes, LocalDateTime deadline, int questionCount, int totalPoints,
        LocalDateTime startedAt, LocalDateTime submittedAt, Long remainingSeconds, List<Question> questions) {

    public record Question(Long answerId, TestQuestionType type, String statement, int points,
                           List<Option> options, List<Long> selectedOptionIds, String answerText) {}

    public record Option(Long id, String label) {}
}
