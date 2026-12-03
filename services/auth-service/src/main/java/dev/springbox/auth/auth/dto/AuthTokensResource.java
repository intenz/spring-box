package dev.springbox.auth.auth.dto;

public record AuthTokensResource(
        String accessToken,
        String idToken,
        String refreshToken,
        long expiresInSeconds
) {
}
