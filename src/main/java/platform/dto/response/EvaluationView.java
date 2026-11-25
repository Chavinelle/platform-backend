package platform.dto.response;

import platform.enums.EvaluationStatus;
import platform.enums.InterviewOpinion;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record EvaluationView(
        Long id,
        Long version,
        Long templateId,
        String templateName,
        String evaluatorName,
        boolean mine,
        EvaluationStatus status,
        InterviewOpinion opinion,
        String comment,
        BigDecimal score,
        LocalDateTime submittedAt,
        Long interviewId,
        LocalDateTime interviewStartsAt,
        List<EvaluationScoreView> scores,
        LocalDateTime updatedAt) {}
