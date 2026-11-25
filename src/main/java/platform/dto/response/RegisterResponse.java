package platform.dto.response;

public record RegisterResponse(Long userId, String email, String role, String message) {}