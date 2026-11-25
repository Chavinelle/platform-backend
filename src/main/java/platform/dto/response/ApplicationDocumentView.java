package platform.dto.response;

import platform.enums.ApplicationDocumentKind;

public record ApplicationDocumentView(Long id, ApplicationDocumentKind kind, String originalName, long sizeBytes) {}