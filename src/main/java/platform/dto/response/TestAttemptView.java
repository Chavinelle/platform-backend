package platform.dto.response;

import platform.enums.TestAttemptStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Passage d'un test, vu par le recruteur. {@code ungradedCount} : questions qui attendent encore une note
 * (questions ouvertes ou code) ; {@code scorePercent} n'est rempli qu'une fois le passage entièrement corrigé.
 */
public record TestAttemptView(
        Long id, Long testId, String testTitle, TestAttemptStatus status,
        LocalDateTime deadline, int durationMinutes, LocalDateTime startedAt, LocalDateTime mustFinishBy,
        LocalDateTime submittedAt, int questionCount,
        BigDecimal autoScore, BigDecimal manualScore, BigDecimal maxScore, BigDecimal scorePercent,
        int ungradedCount, String sentByName, LocalDateTime createdAt) {}
