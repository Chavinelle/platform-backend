package platform.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import platform.entities.TestAttempt;
import platform.entities.TestAttemptAnswer;
import platform.entities.TestQuestion;
import platform.entities.TestQuestionOption;
import platform.enums.TestAttemptStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Correction d'un passage (7.7).
 * <ul>
 *   <li>QCM : tout ou rien. Tous les points si la sélection est exactement l'ensemble des bonnes réponses,
 *       0 sinon (pas de points partiels : une case cochée au hasard ne rapporte rien).</li>
 *   <li>Question ouverte et code : notées par un membre de l'équipe.</li>
 *   <li>Le passage est « corrigé » quand toutes les questions ont une note ; le score est alors calculé.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class TestGrading {

    private final ObjectMapper objectMapper;

    /** À la remise : corrige les QCM, puis met à jour les totaux et le statut. */
    public void autoGrade(TestAttempt a) {
        for (TestAttemptAnswer answer : a.getAnswers()) {
            if (!answer.getQuestionType().isChoice()) continue;
            boolean correct = isExactlyCorrect(answer);
            answer.setAutoCorrect(correct);
            answer.setPointsAwarded(correct ? BigDecimal.valueOf(answer.getPoints()) : BigDecimal.ZERO);
        }
        recompute(a);
    }

    /** Totaux et statut, à partir des points attribués à chaque question. */
    public void recompute(TestAttempt a) {
        BigDecimal auto = BigDecimal.ZERO;
        BigDecimal manual = BigDecimal.ZERO;
        boolean hasManual = false;
        boolean complete = true;
        int max = 0;
        for (TestAttemptAnswer answer : a.getAnswers()) {
            max += answer.getPoints();
            BigDecimal points = answer.getPointsAwarded();
            if (points == null) complete = false;
            if (answer.getQuestionType().isChoice()) {
                auto = auto.add(points == null ? BigDecimal.ZERO : points);
            } else {
                hasManual = true;
                manual = manual.add(points == null ? BigDecimal.ZERO : points);
            }
        }
        a.setMaxScore(BigDecimal.valueOf(max));
        a.setAutoScore(auto);
        a.setManualScore(hasManual ? manual : null);
        if (complete) {
            a.setStatus(TestAttemptStatus.CORRIGE);
            a.setScorePercent(max == 0 ? BigDecimal.ZERO
                    : auto.add(manual).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(max), 2, RoundingMode.HALF_UP));
        } else {
            a.setStatus(TestAttemptStatus.TERMINE);
            a.setScorePercent(null);
        }
    }

    /** Nombre de questions qui attendent encore une note. */
    public static int ungraded(TestAttempt a) {
        return (int) a.getAnswers().stream().filter(x -> x.getPointsAwarded() == null).count();
    }

    public Set<Long> selectedIds(TestAttemptAnswer answer) {
        return new HashSet<>(readIds(answer.getSelectedOptionIds()));
    }

    public List<Long> readIds(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<Long>>() {});
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    public String writeIds(List<Long> ids) {
        try {
            return objectMapper.writeValueAsString(ids);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<TestQuestionOption> options(TestAttemptAnswer answer) {
        TestQuestion q = answer.getQuestion();
        return q == null || !answer.getQuestionType().isChoice() ? List.of() : q.getOptions();
    }

    private boolean isExactlyCorrect(TestAttemptAnswer answer) {
        Set<Long> expected = options(answer).stream()
                .filter(TestQuestionOption::isCorrect)
                .map(TestQuestionOption::getId)
                .collect(Collectors.toSet());
        return !expected.isEmpty() && Objects.equals(expected, selectedIds(answer));
    }
}
