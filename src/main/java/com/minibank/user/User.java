package com.minibank.user;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * JPA entity: one object of this class = one row in the {@code users} table.
 * Hibernate reads and writes rows for us; the table itself is created by Flyway (V1).
 *
 * <p>Design notes:
 * <ul>
 *   <li>No public setters. State changes go through methods with a business meaning,
 *       so nobody can accidentally overwrite a password hash or an id.</li>
 *   <li>The entity never leaves the service layer. Controllers return DTOs instead,
 *       so the password hash can never leak into a JSON response.</li>
 * </ul>
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) // PostgreSQL generates the id
    private Long id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING) // store "ADMIN", not 1, so reordering the enum is safe
    @Column(name = "role", nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Required by JPA (Hibernate creates objects this way when loading rows). */
    protected User() {
    }

    public User(String fullName, String email, String passwordHash, Role role) {
        this.fullName = Objects.requireNonNull(fullName).trim();
        this.email = normalizeEmail(email);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.role = Objects.requireNonNull(role);
        this.status = UserStatus.ACTIVE;
    }

    /** Emails are compared case-insensitively, so we always store them in lower case. */
    public static String normalizeEmail(String email) {
        return Objects.requireNonNull(email).trim().toLowerCase(Locale.ROOT);
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    /** A disabled user can't log in or move money; existing data is kept. */
    public void disable() {
        if (status == UserStatus.DISABLED) {
            throw UserStateException.alreadyDisabled();
        }
        status = UserStatus.DISABLED;
    }

    public void enable() {
        if (status == UserStatus.ACTIVE) {
            throw UserStateException.alreadyActive();
        }
        status = UserStatus.ACTIVE;
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
