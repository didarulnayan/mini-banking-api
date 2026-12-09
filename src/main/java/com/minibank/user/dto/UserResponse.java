package com.minibank.user.dto;

import java.time.Instant;

import com.minibank.user.Role;
import com.minibank.user.User;
import com.minibank.user.UserStatus;

/**
 * What the API returns about a user. Note what is NOT here: the password hash.
 * A Java record is an immutable data class; the compiler writes the constructor,
 * getters, equals, hashCode and toString.
 */
public record UserResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        UserStatus status,
        Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt());
    }
}
