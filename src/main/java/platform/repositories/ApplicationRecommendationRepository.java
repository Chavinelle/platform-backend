package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.ApplicationRecommendation;

import java.util.List;
import java.util.Optional;

public interface ApplicationRecommendationRepository extends JpaRepository<ApplicationRecommendation, Long> {
    List<ApplicationRecommendation> findByApplicationIdOrderByUpdatedAtDesc(Long applicationId);
    Optional<ApplicationRecommendation> findByApplicationIdAndAuthorId(Long applicationId, Long authorId);
}
