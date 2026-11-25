package platform.dto.response;

import platform.enums.ApplicationStatus;
import platform.enums.InterviewOpinion;
import platform.enums.TestAttemptStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Comparaison de 2 à 4 candidats d'une même offre (7.8).
 * {@code criteria} : libellés des critères évalués, dans l'ordre ; {@code criteriaAverages} de chaque candidat
 * est aligné sur cette liste (moyenne des notes sur 5, null si le critère n'a pas été noté).
 */
public record ApplicationComparison(Long jobId, String jobTitle, List<String> criteria, List<Candidate> candidates) {

    /**
     * {@code evaluationsVisible} : false si RG10 masque les évaluations de ce candidat au membre
     * (il doit d'abord soumettre la sienne) ; score global, moyennes et avis sont alors absents.
     */
    public record Candidate(
            Long applicationId, String candidateName, String headline, ApplicationStatus status, String stageName,
            Integer rating, List<String> tags, LocalDateTime appliedAt, int interviewsDone,
            boolean evaluationsVisible, int submittedCount, BigDecimal globalScore,
            List<BigDecimal> criteriaAverages, Map<InterviewOpinion, Long> opinions, List<TestResult> tests) {}

    /** Meilleur résultat corrigé du test ; sinon l'état du dernier envoi. */
    public record TestResult(Long testId, String testTitle, TestAttemptStatus status, BigDecimal scorePercent) {}
}
