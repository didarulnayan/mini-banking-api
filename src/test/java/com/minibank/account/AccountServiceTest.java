package com.minibank.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.minibank.account.dto.AccountResponse;
import com.minibank.account.dto.OpenAccountRequest;
import com.minibank.common.exception.UserNotActiveException;
import com.minibank.security.AuthenticatedUser;
import com.minibank.user.Role;
import com.minibank.user.User;
import com.minibank.user.UserRepository;
import com.minibank.user.UserStatus;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
    private static final AuthenticatedUser CUSTOMER = new AuthenticatedUser(7L, Role.CUSTOMER);
    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1L, Role.ADMIN);

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AccountNumberGenerator numberGenerator;

    @Mock
    private com.minibank.audit.AuditService auditService;

    private AccountService service;
    private User owner;

    @BeforeEach
    void setUp() {
        AccountProperties properties = new AccountProperties("BDT", 5,
                new AccountProperties.DailyTransferLimit(new BigDecimal("50000.00"), new BigDecimal("200000.00")));
        service = new AccountService(accountRepository, userRepository, numberGenerator, properties,
                Clock.fixed(NOW, ZoneOffset.UTC), auditService);

        owner = new User("Ayesha", "ayesha@example.com", "hash", Role.CUSTOMER);
        ReflectionTestUtils.setField(owner, "id", 7L);
    }

    @Test
    void openAccount_createsActiveZeroBalanceAccountWithPolicyFromConfig() {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));
        when(accountRepository.countByOwnerIdAndStatusNot(7L, AccountStatus.CLOSED)).thenReturn(0L);
        when(numberGenerator.next()).thenReturn("1234567890128");

        AccountResponse response = service.openAccount(CUSTOMER, new OpenAccountRequest(AccountType.CURRENT));

        ArgumentCaptor<Account> saved = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(saved.capture());
        assertThat(saved.getValue().getOwner()).isSameAs(owner);
        assertThat(response.accountNumber()).isEqualTo("1234567890128");
        assertThat(response.type()).isEqualTo(AccountType.CURRENT);
        assertThat(response.currency()).isEqualTo("BDT");
        assertThat(response.balance()).isEqualByComparingTo("0");
        assertThat(response.dailyTransferLimit()).isEqualByComparingTo("200000");
        assertThat(response.status()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void openAccount_retriesWhenGeneratedNumberAlreadyExists() {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));
        when(numberGenerator.next()).thenReturn("1111111111116", "1234567890128");
        when(accountRepository.existsByAccountNumber("1111111111116")).thenReturn(true);
        when(accountRepository.existsByAccountNumber("1234567890128")).thenReturn(false);

        AccountResponse response = service.openAccount(CUSTOMER, new OpenAccountRequest(AccountType.SAVINGS));

        assertThat(response.accountNumber()).isEqualTo("1234567890128");
    }

    @Test
    void openAccount_refusesWhenCustomerAlreadyHasMaximumOpenAccounts() {
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));
        when(accountRepository.countByOwnerIdAndStatusNot(7L, AccountStatus.CLOSED)).thenReturn(5L);

        assertThatThrownBy(() -> service.openAccount(CUSTOMER, new OpenAccountRequest(AccountType.SAVINGS)))
                .isInstanceOf(AccountLimitReachedException.class);
        verify(accountRepository, never()).save(any());
    }

    @Test
    void openAccount_refusesDisabledUserEvenWithValidToken() {
        ReflectionTestUtils.setField(owner, "status", UserStatus.DISABLED);
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(owner));

        assertThatThrownBy(() -> service.openAccount(CUSTOMER, new OpenAccountRequest(AccountType.SAVINGS)))
                .isInstanceOf(UserNotActiveException.class);
        verify(accountRepository, never()).save(any());
    }

    @Test
    void getAccount_customerQueryIsScopedToOwner_soOthersAccountsAreNotFound() {
        when(accountRepository.findByAccountNumberAndOwnerId("1234567890128", 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAccount(CUSTOMER, "1234567890128"))
                .isInstanceOf(AccountNotFoundException.class);
        // A customer request must never use the unscoped admin query.
        verify(accountRepository, never()).findByAccountNumber(anyString());
    }

    @Test
    void getAccount_adminCanViewAnyAccount() {
        Account account = new Account("1234567890128", owner, AccountType.SAVINGS, "BDT", new BigDecimal("50000"));
        when(accountRepository.findByAccountNumber("1234567890128")).thenReturn(Optional.of(account));

        AccountResponse response = service.getAccount(ADMIN, "1234567890128");

        assertThat(response.accountNumber()).isEqualTo("1234567890128");
        verify(accountRepository, never()).findByAccountNumberAndOwnerId(anyString(), anyLong());
    }

    @Test
    void closeAccount_locksOwnedAccountAndClosesIt() {
        Account account = new Account("1234567890128", owner, AccountType.SAVINGS, "BDT", new BigDecimal("50000"));
        when(accountRepository.findOwnedForUpdate("1234567890128", 7L)).thenReturn(Optional.of(account));

        AccountResponse response = service.closeAccount(CUSTOMER, "1234567890128");

        assertThat(response.status()).isEqualTo(AccountStatus.CLOSED);
        assertThat(response.closedAt()).isEqualTo(NOW);
    }

    @Test
    void closeAccount_othersAccountIsNotFound() {
        when(accountRepository.findOwnedForUpdate("1234567890128", 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.closeAccount(CUSTOMER, "1234567890128"))
                .isInstanceOf(AccountNotFoundException.class);
    }
}
