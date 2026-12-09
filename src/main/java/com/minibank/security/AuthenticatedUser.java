package com.minibank.security;

import com.minibank.user.Role;

/**
 * Who is making the current request, taken from the verified JWT.
 * Services receive this instead of the raw token, so they don't depend on JWT details
 * and are easy to unit-test.
 */
public record AuthenticatedUser(Long id, Role role) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
