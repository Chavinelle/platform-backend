package platform.services;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import platform.entities.Evaluation;
import platform.entities.EvaluationScore;
import platform.entities.Job;
import platform.entities.User;
import platform.enums.EvaluationStatus;
import platform.security.Actor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Score d'une évaluation (7.3) et masquage des évaluations des autres (RG10, 7.4). */
class EvaluationRulesTest {

    private static EvaluationScore score(int weight, int value) {
        EvaluationScore s = new EvaluationScore();
        s.setWeight(weight);
        s.setScore((short) value);
        return s;
    }

    private static User user(long id) {
        User u = new User();
        u.setId(id);
        return u;
    }

    private static Evaluation evaluation(EvaluationStatus status) {
        Evaluation e = new Evaluation();
        e.setStatus(status);
        return e;
    }

    @Nested
    @DisplayName("Score d'une évaluation (moyenne pondérée sur 5, ramenée sur 100)")
    class Score {

        @Test
        @DisplayName("Toutes les notes à 5 → 100")
        void allMax() {
            assertThat(EvaluationService.score(List.of(score(1, 5), score(3, 5)))).isEqualByComparingTo("100");
        }

        @Test
        @DisplayName("Les poids comptent : (2×5 + 1×2) / 3 × 20 = 80")
        void weighted() {
            assertThat(EvaluationService.score(List.of(score(2, 5), score(1, 2)))).isEqualByComparingTo("80.00");
        }

        @Test
        @DisplayName("Arrondi à deux décimales : (4 + 4 + 5) / 3 × 20 = 86,67")
        void rounding() {
            assertThat(EvaluationService.score(List.of(score(1, 4), score(1, 4), score(1, 5)))).isEqualByComparingTo("86.67");
        }
    }

    @Nested
    @DisplayName("RG10 : qui voit les évaluations des autres")
    class Visibility {

        private final Job job = new Job();
        private final Actor recruiter = new Actor(10L, 1L, "RECRUTEUR");

        @Test
        @DisplayName("Membre qui n'évalue pas (aucune évaluation, non désigné) → voit tout")
        void nonEvaluatorSeesAll() {
            assertThat(EvaluationService.othersVisible(recruiter, job, List.of())).isTrue();
        }

        @Test
        @DisplayName("Brouillon en cours → ne voit rien")
        void draftHidesOthers() {
            assertThat(EvaluationService.othersVisible(recruiter, job, List.of(evaluation(EvaluationStatus.BROUILLON)))).isFalse();
        }

        @Test
        @DisplayName("Évaluation soumise → voit les autres")
        void submittedShowsOthers() {
            assertThat(EvaluationService.othersVisible(recruiter, job, List.of(evaluation(EvaluationStatus.SOUMISE)))).isTrue();
        }

        @Test
        @DisplayName("Une soumise et un brouillon (deux grilles) → voit les autres")
        void submittedAndDraft() {
            assertThat(EvaluationService.othersVisible(recruiter, job,
                    List.of(evaluation(EvaluationStatus.BROUILLON), evaluation(EvaluationStatus.SOUMISE)))).isTrue();
        }

        @Test
        @DisplayName("Désigné évaluateur de l'offre, pas encore commencé → ne voit rien")
        void designatedEvaluator() {
            job.getEvaluators().add(user(10L));
            assertThat(EvaluationService.othersVisible(recruiter, job, List.of())).isFalse();
        }

        @Test
        @DisplayName("Manager de l'offre, pas encore évalué → ne voit rien")
        void jobManager() {
            job.setManager(user(10L));
            assertThat(EvaluationService.othersVisible(recruiter, job, List.of())).isFalse();
        }

        @Test
        @DisplayName("Rôle manager sans évaluation soumise → ne voit rien")
        void managerRole() {
            assertThat(EvaluationService.othersVisible(new Actor(11L, 1L, "MANAGER"), job, List.of())).isFalse();
        }

        @Test
        @DisplayName("Rôle manager après soumission → voit les autres")
        void managerAfterSubmit() {
            assertThat(EvaluationService.othersVisible(new Actor(11L, 1L, "MANAGER"), job,
                    List.of(evaluation(EvaluationStatus.SOUMISE)))).isTrue();
        }
    }
}
