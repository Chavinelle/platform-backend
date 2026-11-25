package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Education;

import java.util.List;
import java.util.Optional;

public interface EducationRepository extends JpaRepository<Education, Long> {
    List<Education> findByProfileIdOrderByStartDateDesc(Long profileId);
    Optional<Education> findByIdAndProfileId(Long id, Long profileId);
    long countByProfileId(Long profileId);
}
