package platform.dto.response;

import platform.enums.SkillLevel;

public record SkillResponse(Long id, String name, SkillLevel level) {}