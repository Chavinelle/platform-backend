package platform.dto.response;

import platform.enums.LanguageLevel;

public record LanguageResponse(Long id, String name, LanguageLevel level) {}