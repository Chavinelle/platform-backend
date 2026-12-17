package platform.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import platform.entities.TestAttempt;
import platform.entities.TestAttemptAnswer;
import platform.entities.TestQuestion;
import platform.entities.TestQuestionOption;
import platform.enums.TestAttemptStatus;
import platform.enums.TestQuestionType;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Correction automatique des tests en ligne (7.7) : QCM en tout ou rien, score calculé quand tout est noté. */
class TestGradingTest {

    private final TestGrading grading = new TestGrading(new ObjectMapper());

    // ---- fabrique ----

    /** Question à choix : options 1..n, {@code correct} = identifiants des bonnes réponses. */
    private static TestAttemptAnswer choice(TestQuestionType type, int points, List<Long> correct, String selectedJson) {
        TestQuestion q = new TestQuestion();
        q.setQuestionType(type);
        for (long id = 1; id <= 4; id++) {
            TestQuestionOption o = new TestQuestionOption();
            o.setId(id);
            o.setCorrect(correct.contains(id));
            q.getOptions().add(o);
        }
        TestAttemptAnswer a = new TestAttemptAnswer();
        a.setQuestion(q);
        a.setQuestionType(type);
        a.setPoints(points);
        a.setSelectedOptionIds(selectedJson);
        return a;
    }

    private static TestAttemptAnswer open(int points, BigDecimal awarded) {
        TestAttemptAnswer a = new TestAttemptAnswer();
        a.setQuestionType(TestQuestionType.TEXTE);
        a.setPoints(points);
        a.setPointsAwarded(awarded);
        return a;
    }

    private static TestAttempt attempt(TestAttemptAnswer... answers) {
        TestAttempt t = new TestAttempt();
        t.getAnswers().addAll(List.of(answers));
        return t;
    }

    // ---- QCM ----

    @Test
    @DisplayName("QCM à réponse unique : la bonne réponse rapporte tous les points")
    void singleChoiceCorrect() {
        TestAttemptAnswer a = choice(TestQuestionType.QCM_UNIQUE, 3, List.of(2L), "[2]");
        grading.autoGrade(attempt(a));
        assertThat(a.getAutoCorrect()).isTrue();
        assertThat(a.getPointsAwarded()).isEqualByComparingTo("3");
    }

    @Test
    @DisplayName("QCM à réponse unique : une mauvaise réponse rapporte 0")
    void singleChoiceWrong() {
        TestAttemptAnswer a = choice(TestQuestionType.QCM_UNIQUE, 3, List.of(2L), "[1]");
        grading.autoGrade(attempt(a));
        assertThat(a.getAutoCorrect()).isFalse();
        assertThat(a.getPointsAwarded()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("QCM multiple : l'ordre des cases cochées n'a pas d'importance")
    void multipleChoiceOrderIgnored() {
        TestAttemptAnswer a = choice(TestQuestionType.QCM_MULTIPLE, 2, List.of(1L, 3L), "[3,1]");
        grading.autoGrade(attempt(a));
        assertThat(a.getPointsAwarded()).isEqualByComparingTo("2");
    }

    @Test
    @DisplayName("QCM multiple : pas de points partiels (réponse incomplète ou case en trop → 0)")
    void multipleChoiceAllOrNothing() {
        TestAttemptAnswer incomplete = choice(TestQuestionType.QCM_MULTIPLE, 2, List.of(1L, 3L), "[1]");
        TestAttemptAnswer extra = choice(TestQuestionType.QCM_MULTIPLE, 2, List.of(1L, 3L), "[1,3,4]");
        TestAttemptAnswer everything = choice(TestQuestionType.QCM_MULTIPLE, 2, List.of(1L, 3L), "[1,2,3,4]");
        grading.autoGrade(attempt(incomplete, extra, everything));
        assertThat(List.of(incomplete, extra, everything))
                .allSatisfy(x -> assertThat(x.getPointsAwarded()).isEqualByComparingTo("0"));
    }

    @Test
    @DisplayName("QCM sans réponse, ou réponse illisible : 0 point, sans erreur")
    void noOrMalformedSelection() {
        TestAttemptAnswer none = choice(TestQuestionType.QCM_UNIQUE, 1, List.of(1L), null);
        TestAttemptAnswer malformed = choice(TestQuestionType.QCM_UNIQUE, 1, List.of(1L), "pas du json");
        grading.autoGrade(attempt(none, malformed));
        assertThat(none.getPointsAwarded()).isEqualByComparingTo("0");
        assertThat(malformed.getPointsAwarded()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Question sans bonne réponse définie : jamais correcte (même sans case cochée)")
    void questionWithoutCorrectOption() {
        TestAttemptAnswer a = choice(TestQuestionType.QCM_UNIQUE, 1, List.of(), "[]");
        grading.autoGrade(attempt(a));
        assertThat(a.getAutoCorrect()).isFalse();
    }

    // ---- statut et score ----

    @Test
    @DisplayName("Uniquement des QCM : corrigé dès la remise, score en pourcentage")
    void onlyChoicesIsGraded() {
        TestAttempt t = attempt(
                choice(TestQuestionType.QCM_UNIQUE, 2, List.of(1L), "[1]"),
                choice(TestQuestionType.QCM_UNIQUE, 1, List.of(1L), "[2]"));
        grading.autoGrade(t);
        assertThat(t.getStatus()).isEqualTo(TestAttemptStatus.CORRIGE);
        assertThat(t.getMaxScore()).isEqualByComparingTo("3");
        assertThat(t.getAutoScore()).isEqualByComparingTo("2");
        assertThat(t.getManualScore()).isNull();
        assertThat(t.getScorePercent()).isEqualByComparingTo("66.67");
    }

    @Test
    @DisplayName("Question ouverte non notée : passage « terminé », pas encore de score")
    void openQuestionPending() {
        TestAttempt t = attempt(choice(TestQuestionType.QCM_UNIQUE, 2, List.of(1L), "[1]"), open(3, null));
        grading.autoGrade(t);
        assertThat(t.getStatus()).isEqualTo(TestAttemptStatus.TERMINE);
        assertThat(t.getScorePercent()).isNull();
        assertThat(TestGrading.ungraded(t)).isEqualTo(1);
    }

    @Test
    @DisplayName("Question ouverte notée ensuite : score = (auto + manuel) / maximum")
    void openQuestionGradedLater() {
        TestAttemptAnswer text = open(3, null);
        TestAttempt t = attempt(choice(TestQuestionType.QCM_UNIQUE, 2, List.of(1L), "[1]"), text);
        grading.autoGrade(t);
        text.setPointsAwarded(new BigDecimal("1.5"));
        grading.recompute(t);
        assertThat(t.getStatus()).isEqualTo(TestAttemptStatus.CORRIGE);
        assertThat(t.getManualScore()).isEqualByComparingTo("1.5");
        assertThat(t.getScorePercent()).isEqualByComparingTo("70.00");
        assertThat(TestGrading.ungraded(t)).isZero();
    }

    @Test
    @DisplayName("Test sans point : score de 0 %, sans division par zéro")
    void zeroPoints() {
        TestAttempt t = attempt(open(0, BigDecimal.ZERO));
        grading.recompute(t);
        assertThat(t.getScorePercent()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("La correction automatique ne touche pas aux notes des questions ouvertes")
    void autoGradeLeavesOpenQuestions() {
        TestAttemptAnswer text = open(4, new BigDecimal("2"));
        grading.autoGrade(attempt(text));
        assertThat(text.getPointsAwarded()).isEqualByComparingTo("2");
        assertThat(text.getAutoCorrect()).isNull();
    }
}
