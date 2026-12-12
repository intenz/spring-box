package dev.springbox.interaction.config;

import java.time.Instant;
import java.util.Map;

public record ApiErrorResponse(
        int status,
        String errorCode,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp
) {
    public static ApiErrorResponse of(int status, String errorCode, String message) {
        return new ApiErrorResponse(status, errorCode, message, Map.of(), Instant.now());
    }

    public static ApiErrorResponse validation(String message, Map<String, String> fieldErrors) {
        return new ApiErrorResponse(400, "VALIDATION_ERROR", message, fieldErrors, Instant.now());
    }
}
