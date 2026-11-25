package platform.dto.response;

import platform.enums.StageKind;

public record StageResponse(Long id, String name, int sortOrder, String color,
                            StageKind kind, boolean locked) {}