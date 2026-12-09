package com.minibank.auth.dto;

import java.time.Instant;

/**
 * Returned after a successful login. The client sends {@code accessToken} back on
 * every request in the header {@code Authorization: Bearer <accessToken>}.
 */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        Instant expiresAt) {

    public static AuthResponse bearer(String token, long expiresInSeconds, Instant expiresAt) {
        return new AuthResponse(token, "Bearer", expiresInSeconds, expiresAt);
    }
}
