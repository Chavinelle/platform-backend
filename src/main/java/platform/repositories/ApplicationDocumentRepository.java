package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.ApplicationDocument;
import platform.enums.ApplicationDocumentKind;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ApplicationDocumentRepository extends JpaRepository<ApplicationDocument, Long> {
    List<ApplicationDocument> findByApplicationId(Long applicationId);
    Optional<ApplicationDocument> findByIdAndApplicationId(Long id, Long applicationId);
    List<ApplicationDocument> findByApplicationIdInAndKind(Collection<Long> applicationIds, ApplicationDocumentKind kind);
}