package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.TalentList;

import java.util.List;
import java.util.Optional;

public interface TalentListRepository extends JpaRepository<TalentList, Long> {
    List<TalentList> findByCompanyIdOrderByNameAsc(Long companyId);
    Optional<TalentList> findByIdAndCompanyId(Long id, Long companyId);
}
