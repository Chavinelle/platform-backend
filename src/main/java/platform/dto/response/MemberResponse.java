package platform.dto.response;

import platform.enums.UserStatus;

import java.time.LocalDateTime;

public record MemberResponse(Long id, String firstName, String lastName, String email, String role,
                             UserStatus status, boolean emailVerified, LocalDateTime createdAt,
                             boolean you) {}