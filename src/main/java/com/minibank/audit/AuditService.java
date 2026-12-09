package com.minibank.audit;

import java.time.Clock;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.minibank.common.exception.BusinessException;

import tools.jackson.databind.json.JsonMapper;

/**
 * Writes audit records.
 *
 * <p><b>Successful actions</b> are recorded with {@link #record} from inside the service
 * method's {@code @Transactional}. {@code repository.save} joins that transaction, so the
 * action and its audit row commit together or not at all: there is never a transfer
 * without an audit record, nor an audit record for a transfer that rolled back.
 *
 * <p><b>Rejected actions</b> (insufficient funds, freezing a closed account...) roll their
 * transaction back, which would also erase an audit row written inside it. So controllers
 * wrap the call in {@link #recordFailures}: it runs outside any transaction, and when a
 * {@link BusinessException} comes out it saves a FAILURE row in its own short
 * transaction (Spring Data's save() starts one when none is active), then rethrows.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final int MAX_DETAILS_LENGTH = 2000;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AuditLogRepository repository;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Records a successful action, in the caller's transaction. */
    public void record(AuditEvent event) {
        repository.save(toEntity(event, AuditOutcome.SUCCESS, null));
    }

    /**
     * Records a FAILURE in the caller's transaction. Only for transactions that commit
     * despite the failure, e.g. login uses {@code noRollbackFor = InvalidCredentialsException}.
     */
    public void recordRejected(AuditEvent event, String errorCode) {
        repository.save(toEntity(event, AuditOutcome.FAILURE, errorCode));
    }

    /**
     * Runs {@code action}; if it fails with a business rule, records a FAILURE row with
     * the error code and rethrows. Call only from code that is NOT inside a transaction
     * (controllers), otherwise the failure row would be rolled back too.
     */
    public <T> T recordFailures(AuditEvent event, Supplier<T> action) {
        try {
            return action.get();
        } catch (BusinessException ex) {
            recordFailure(event, ex.getCode());
            throw ex;
        }
    }

    /** Records a failed action. Never lets an audit problem hide the original error. */
    public void recordFailure(AuditEvent event, String errorCode) {
        try {
            repository.save(toEntity(event, AuditOutcome.FAILURE, errorCode));
        } catch (RuntimeException auditError) {
            log.error("Could not write FAILURE audit record for {}", event.action(), auditError);
        }
    }

    private AuditLog toEntity(AuditEvent event, AuditOutcome outcome, String errorCode) {
        var details = new java.util.LinkedHashMap<>(event.details());
        if (errorCode != null) {
            details.put("errorCode", errorCode);
        }
        return new AuditLog(clock.instant(), event.actorUserId(), event.actorRole(), event.action(), outcome,
                event.targetType(), event.targetId(), currentClientIp(), toJson(details));
    }

    private static String toJson(java.util.Map<String, Object> details) {
        if (details.isEmpty()) {
            return null;
        }
        String json = JSON.writeValueAsString(details);
        return json.length() <= MAX_DETAILS_LENGTH ? json : "{\"truncated\":true}";
    }

    /**
     * The address of the direct client. X-Forwarded-For is deliberately NOT trusted here:
     * anyone can send that header. Behind a real proxy, configure
     * {@code server.forward-headers-strategy} so Spring replaces the remote address safely.
     */
    private static String currentClientIp() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            return servlet.getRequest().getRemoteAddr();
        }
        return null;
    }
}
