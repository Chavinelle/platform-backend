package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Skill;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SkillRepository extends JpaRepository<Skill,Long> {
    List<Skill> findByProfileIdOrderByNameAsc(Long profileId);
    Optional<Skill> findByIdAndProfileId(Long id, Long profileId);
    boolean existsByProfileIdAndNameIgnoreCase(Long profileId, String name);
    long countByProfileId(Long profileId);
    List<Skill> findByProfileIdInOrderByNameAsc(Collection<Long> profileIds);
}
