package platform.dto.response;

import platform.enums.TestQuestionType;

import java.math.BigDecimal;
import java.util.List;

/**
 * Réponses d'un passage terminé, pour la correction (vue interne : bonnes réponses et commentaires
 * des correcteurs compris, jamais montrés au candidat, RG7).
 */
public record TestAttemptDetail(TestAttemptView attempt, List<Answer> answers) {

    /** {@code autoCorrect} : QCM juste ou non (null pour une question corrigée à la main). */
    public record Answer(Long answerId, TestQuestionType type, String statement, int points,
                         List<Option> options, String answerText, Boolean autoCorrect,
                         BigDecimal pointsAwarded, String graderComment) {}

    public record Option(Long id, String label, boolean correct, boolean selected) {}
}
