package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Language;

import java.util.List;
import java.util.Optional;

public interface LanguageRepository extends JpaRepository<Language,Long> {
    List<Language> findByProfileIdOrderByNameAsc(Long profileId);
    Optional<Language> findByIdAndProfileId(Long id, Long profileId);
    boolean existsByProfileIdAndNameIgnoreCase(Long profileId, String name);
    long countByProfileId(Long profileId);
}
