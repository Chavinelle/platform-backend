package platform.dto.response;

public record EvaluationScoreView(Long id, String label, int weight, int percent, Short score, String comment) {}
