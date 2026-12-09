package com.minibank.security;

import org.springframework.security.oauth2.jwt.Jwt;

import com.minibank.user.Role;

/**
 * Reads the logged-in user from a verified token. The values come from signed claims
 * ("sub" and "role"), never from the request body or URL, so they cannot be faked.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static Long id(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }

    public static AuthenticatedUser from(Jwt jwt) {
        return new AuthenticatedUser(id(jwt), Role.valueOf(jwt.getClaimAsString(JwtConfig.ROLE_CLAIM)));
    }
}
