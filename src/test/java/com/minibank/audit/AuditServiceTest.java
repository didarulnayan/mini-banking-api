package com.minibank.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.minibank.account.InsufficientFundsException;
import com.minibank.security.AuthenticatedUser;
import com.minibank.user.Role;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
    private static final AuthenticatedUser AYESHA = new AuthenticatedUser(7L, Role.CUSTOMER);

    @Mock AuditLogRepository repository;
    private AuditService service;

    @BeforeEach
    void setUp() {
        service = new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private AuditEvent transferAttempt() {
        return AuditEvent.of(AuditAction.TRANSFER).actor(AYESHA)
                .target(AuditTargetType.ACCOUNT, "1111111111116")
                .detail("amount", new BigDecimal("250.00"))
                .detail("description", null);   // nulls are skipped
    }

    @Test
    void recordWritesSuccessWithJsonDetails() {
        service.record(transferAttempt());

        ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(saved.capture());
        AuditLog log = saved.getValue();
        assertThat(log.getOutcome()).isEqualTo(AuditOutcome.SUCCESS);
        assertThat(log.getActorUserId()).isEqualTo(7L);
        assertThat(log.getActorRole()).isEqualTo(Role.CUSTOMER);
        assertThat(log.getTargetType()).isEqualTo(AuditTargetType.ACCOUNT);
        assertThat(log.getOccurredAt()).isEqualTo(NOW);
        assertThat(log.getDetails()).isEqualTo("{\"amount\":250.00}");
    }

    @Test
    void recordFailuresSavesFailureWithErrorCodeAndRethrows() {
        assertThatThrownBy(() -> service.recordFailures(transferAttempt(), () -> {
            throw new InsufficientFundsException();
        })).isInstanceOf(InsufficientFundsException.class);

        ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getOutcome()).isEqualTo(AuditOutcome.FAILURE);
        assertThat(saved.getValue().getDetails()).contains("\"errorCode\":\"INSUFFICIENT_FUNDS\"");
    }

    @Test
    void recordFailuresWritesNothingWhenTheActionSucceeds() {
        String result = service.recordFailures(transferAttempt(), () -> "ok");

        assertThat(result).isEqualTo("ok");
        verify(repository, never()).save(any());   // the service itself records the success
    }

    @Test
    void anAuditOutageNeverHidesTheOriginalError() {
        when(repository.save(any())).thenThrow(new IllegalStateException("database down"));

        assertThatThrownBy(() -> service.recordFailures(transferAttempt(), () -> {
            throw new InsufficientFundsException();
        })).isInstanceOf(InsufficientFundsException.class);
    }
}
