package platform.dto.response;

import platform.enums.RecommendationVerdict;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Recommandations d'une candidature. {@code canRecommend} : l'utilisateur est manager et la candidature est en cours ;
 * {@code mine} : sa propre recommandation, s'il en a donné une.
 */
public record RecommendationResponse(boolean canRecommend, Item mine, List<Item> items) {
    public record Item(Long id, String authorName, RecommendationVerdict verdict, String comment,
                       LocalDateTime createdAt, LocalDateTime updatedAt, boolean mine) {}
}
