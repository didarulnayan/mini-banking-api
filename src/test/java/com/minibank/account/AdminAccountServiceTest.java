package com.minibank.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditEvent;
import com.minibank.audit.AuditService;
import com.minibank.security.AuthenticatedUser;
import com.minibank.user.Role;
import com.minibank.user.User;

@ExtendWith(MockitoExtension.class)
class AdminAccountServiceTest {

    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1L, Role.ADMIN);
    private static final String NUMBER = "1111111111116";

    @Mock AccountRepository accountRepository;
    @Mock AuditService auditService;
    private AdminAccountService service;
    private Account account;

    @BeforeEach
    void setUp() {
        service = new AdminAccountService(accountRepository, auditService);
        User owner = new User("Ayesha", "ayesha@example.com", "hash", Role.CUSTOMER);
        ReflectionTestUtils.setField(owner, "id", 7L);
        account = new Account(NUMBER, owner, AccountType.SAVINGS, "BDT", new BigDecimal("50000.00"));
    }

    @Test
    void freezeLocksTheRowChangesStatusAndAuditsTheReason() {
        when(accountRepository.findByAccountNumberForUpdate(NUMBER)).thenReturn(Optional.of(account));

        var response = service.freeze(ADMIN, NUMBER, "  Fraud report #42 ");

        assertThat(response.status()).isEqualTo(AccountStatus.FROZEN);
        ArgumentCaptor<AuditEvent> event = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditService).record(event.capture());
        assertThat(event.getValue().action()).isEqualTo(AuditAction.ACCOUNT_FROZEN);
        assertThat(event.getValue().actorUserId()).isEqualTo(1L);
        assertThat(event.getValue().details()).containsEntry("reason", "Fraud report #42");
    }

    @Test
    void freezingTwiceIsAConflictAndIsNotAuditedAsSuccess() {
        account.freeze();
        when(accountRepository.findByAccountNumberForUpdate(NUMBER)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.freeze(ADMIN, NUMBER, "again"))
                .extracting("code").isEqualTo("ACCOUNT_FROZEN");
        verify(auditService, never()).record(any());
    }

    @Test
    void unfreezeRequiresAFrozenAccount() {
        when(accountRepository.findByAccountNumberForUpdate(NUMBER)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> service.unfreeze(ADMIN, NUMBER, "mistake"))
                .extracting("code").isEqualTo("ACCOUNT_NOT_FROZEN");
    }

    @Test
    void unknownAccountIsNotFound() {
        when(accountRepository.findByAccountNumberForUpdate(NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.freeze(ADMIN, NUMBER, "x")).isInstanceOf(AccountNotFoundException.class);
    }
}
