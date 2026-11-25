package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Experience;

import java.util.List;
import java.util.Optional;

public interface ExperienceRepository extends JpaRepository<Experience, Long> {
    List<Experience> findByProfileIdOrderByStartDateDesc(Long profileId);
    Optional<Experience> findByIdAndProfileId(Long id, Long profileId);
    long countByProfileId(Long profileId);
}