package platform.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Évaluations d'une candidature vues par l'utilisateur.
 * RG10 : tant qu'un évaluateur n'a pas soumis la sienne, {@code others} est vide, {@code globalScore} est null
 * et seul {@code submittedCount} indique combien d'évaluations ont été rendues.
 */
public record EvaluationsResponse(
        List<EvaluationView> mine,
        List<EvaluationView> others,
        boolean othersVisible,
        int submittedCount,
        BigDecimal globalScore) {}
