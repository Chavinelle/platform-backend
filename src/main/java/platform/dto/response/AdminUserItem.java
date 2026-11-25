package platform.dto.response;

import platform.enums.UserStatus;

import java.time.LocalDateTime;

/** Compte vu par le super administrateur. */
public record AdminUserItem(Long id, String firstName, String lastName, String email, String role, UserStatus status,
                            boolean emailVerified, Long companyId, String companyName, LocalDateTime createdAt,
                            LocalDateTime erasedAt) {}
