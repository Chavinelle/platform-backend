package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.EmailTemplate;

import java.util.List;
import java.util.Optional;

public interface EmailTemplateRepository extends JpaRepository<EmailTemplate, Long> {
    List<EmailTemplate> findByCompanyId(Long companyId);
    Optional<EmailTemplate> findByCompanyIdAndTemplateType(Long companyId, String templateType);
}
