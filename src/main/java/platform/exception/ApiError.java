package platform.exception;

import java.time.LocalDateTime;
import java.util.Map;

public record ApiError(
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors   // null sauf erreurs de validation
) {
    public static ApiError of(int status, String error, String message, String path) {
        return new ApiError(LocalDateTime.now(), status, error, message, path, null);
    }

    public static ApiError ofValidation(String message, String path, Map<String, String> fields) {
        return new ApiError(LocalDateTime.now(), 400, "Bad Request", message, path, fields);
    }
}