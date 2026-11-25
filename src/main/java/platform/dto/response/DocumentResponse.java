package platform.dto.response;

import platform.enums.DocumentType;
import java.time.LocalDateTime;

public record DocumentResponse(Long id, DocumentType docType, String originalName,
                               String contentType, long sizeBytes,
                               boolean defaultDocument, LocalDateTime uploadedAt) {}