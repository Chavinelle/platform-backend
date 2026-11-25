package platform.dto.response;

/** {@code percent} : part du critère dans le score global (poids / total des poids). */
public record CriterionResponse(Long id, String label, String description, int weight, int percent) {}
