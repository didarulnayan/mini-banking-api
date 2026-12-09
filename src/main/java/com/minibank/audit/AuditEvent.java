package com.minibank.audit;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.minibank.security.AuthenticatedUser;
import com.minibank.user.Role;
import com.minibank.user.User;

/**
 * Describes one auditable action before it is written. Built fluently:
 * <pre>
 * AuditEvent.of(AuditAction.ACCOUNT_FROZEN)
 *         .actor(caller)
 *         .target(AuditTargetType.ACCOUNT, accountNumber)
 *         .detail("reason", reason);
 * </pre>
 */
public final class AuditEvent {

    private final AuditAction action;
    private Long actorUserId;
    private Role actorRole;
    private AuditTargetType targetType;
    private String targetId;
    private final Map<String, Object> details = new LinkedHashMap<>();

    private AuditEvent(AuditAction action) {
        this.action = action;
    }

    public static AuditEvent of(AuditAction action) {
        return new AuditEvent(action);
    }

    public AuditEvent actor(AuthenticatedUser user) {
        this.actorUserId = user.id();
        this.actorRole = user.role();
        return this;
    }

    public AuditEvent actor(User user) {
        this.actorUserId = user.getId();
        this.actorRole = user.getRole();
        return this;
    }

    public AuditEvent target(AuditTargetType type, Object id) {
        this.targetType = type;
        this.targetId = id == null ? null : id.toString();
        return this;
    }

    /** Null values are skipped, so callers can pass optional fields without checks. */
    public AuditEvent detail(String name, Object value) {
        if (value != null) {
            details.put(name, value);
        }
        return this;
    }

    public AuditAction action() {
        return action;
    }

    public Long actorUserId() {
        return actorUserId;
    }

    public Role actorRole() {
        return actorRole;
    }

    public AuditTargetType targetType() {
        return targetType;
    }

    public String targetId() {
        return targetId;
    }

    public Map<String, Object> details() {
        return Collections.unmodifiableMap(details);
    }
}
