package com.minibank.audit;

import java.time.Instant;
import java.util.Objects;

import org.hibernate.annotations.Immutable;

import com.minibank.user.Role;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One audit record. The actor is stored as a plain id (not a {@code @ManyToOne User}):
 * the log is read in bulk by admins and never needs the full user object.
 */
@Entity
@Immutable
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "actor_user_id", updatable = false)
    private Long actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", length = 20, updatable = false)
    private Role actorRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 50, updatable = false)
    private AuditAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 10, updatable = false)
    private AuditOutcome outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 30, updatable = false)
    private AuditTargetType targetType;

    @Column(name = "target_id", length = 64, updatable = false)
    private String targetId;

    @Column(name = "client_ip", length = 45, updatable = false)
    private String clientIp;

    @Column(name = "details", updatable = false)
    private String details;

    protected AuditLog() {
    }

    AuditLog(Instant occurredAt, Long actorUserId, Role actorRole, AuditAction action, AuditOutcome outcome,
             AuditTargetType targetType, String targetId, String clientIp, String details) {
        this.occurredAt = Objects.requireNonNull(occurredAt);
        this.actorUserId = actorUserId;
        this.actorRole = actorRole;
        this.action = Objects.requireNonNull(action);
        this.outcome = Objects.requireNonNull(outcome);
        this.targetType = targetType;
        this.targetId = targetId;
        this.clientIp = clientIp;
        this.details = details;
    }

    public Long getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Long getActorUserId() {
        return actorUserId;
    }

    public Role getActorRole() {
        return actorRole;
    }

    public AuditAction getAction() {
        return action;
    }

    public AuditOutcome getOutcome() {
        return outcome;
    }

    public AuditTargetType getTargetType() {
        return targetType;
    }

    public String getTargetId() {
        return targetId;
    }

    public String getClientIp() {
        return clientIp;
    }

    public String getDetails() {
        return details;
    }
}
