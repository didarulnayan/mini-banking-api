package com.minibank.audit;

import java.time.Instant;

import com.minibank.user.Role;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** {@code details} is returned as a JSON object, not as an escaped string. */
public record AuditLogResponse(
        Long id,
        Instant occurredAt,
        Long actorUserId,
        Role actorRole,
        AuditAction action,
        AuditOutcome outcome,
        AuditTargetType targetType,
        String targetId,
        String clientIp,
        JsonNode details) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(log.getId(), log.getOccurredAt(), log.getActorUserId(), log.getActorRole(),
                log.getAction(), log.getOutcome(), log.getTargetType(), log.getTargetId(), log.getClientIp(),
                log.getDetails() == null ? null : JSON.readTree(log.getDetails()));
    }
}
