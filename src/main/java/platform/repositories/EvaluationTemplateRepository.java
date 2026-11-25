package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.EvaluationTemplate;

import java.util.List;
import java.util.Optional;

public interface EvaluationTemplateRepository extends JpaRepository<EvaluationTemplate, Long> {
    List<EvaluationTemplate> findByCompanyIdOrderByNameAsc(Long companyId);
    Optional<EvaluationTemplate> findByIdAndCompanyId(Long id, Long companyId);
    Optional<EvaluationTemplate> findByCompanyIdAndDefaultTemplateTrue(Long companyId);
}
