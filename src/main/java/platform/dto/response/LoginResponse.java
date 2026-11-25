package platform.dto.response;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        Long userId,
        String email,
        String firstName,
        String lastName,
        String role
) {}