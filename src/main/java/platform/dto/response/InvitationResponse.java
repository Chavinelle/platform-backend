package platform.dto.response;

import platform.enums.InvitationStatus;

import java.time.LocalDateTime;

public record InvitationResponse(Long id, String email, String role, InvitationStatus status,
                                 LocalDateTime expiresAt, LocalDateTime createdAt, String invitedBy) {}