package platform.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import platform.entities.Document;
import platform.enums.DocumentType;

import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document,Long> {
    List<Document> findByProfileIdOrderByUploadedAtDesc(Long profileId);
    Optional<Document> findByIdAndProfileId(Long id, Long profileId);
    long countByProfileId(Long profileId);
    boolean existsByProfileIdAndDocTypeAndDefaultDocumentTrue(Long profileId, DocumentType docType);
    List<Document> findByProfileIdAndDocType(Long profileId, DocumentType docType);
    Optional<Document> findFirstByProfileIdAndDocTypeOrderByUploadedAtDesc(Long profileId, DocumentType docType);
    boolean existsByProfileIdAndDocType(Long profileId, DocumentType docType);
    Optional<Document> findFirstByProfileIdAndDocTypeAndDefaultDocumentTrue(Long profileId, DocumentType docType);
}
