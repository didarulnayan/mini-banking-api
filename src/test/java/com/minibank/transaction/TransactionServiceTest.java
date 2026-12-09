package com.minibank.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.minibank.account.Account;
import com.minibank.account.AccountNotFoundException;
import com.minibank.account.AccountRepository;
import com.minibank.account.AccountStatus;
import com.minibank.account.AccountType;
import com.minibank.account.InsufficientFundsException;
import com.minibank.common.exception.BusinessException;
import com.minibank.common.exception.UserNotActiveException;
import com.minibank.security.AuthenticatedUser;
import com.minibank.transaction.dto.AmountRequest;
import com.minibank.transaction.dto.TransferRequest;
import com.minibank.user.Role;
import com.minibank.user.User;
import com.minibank.user.UserRepository;
import com.minibank.user.UserStatus;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    /** 2026-12-08 10:00 UTC = 16:00 in Dhaka. */
    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");
    private static final AuthenticatedUser AYESHA = new AuthenticatedUser(7L, Role.CUSTOMER);
    private static final String SOURCE = "1111111111116";
    private static final String DEST = "2222222222224";
    private static final String KEY = "key-0001-abcdef";

    @Mock BankTransactionRepository transactionRepository;
    @Mock AccountRepository accountRepository;
    @Mock UserRepository userRepository;
    @Mock com.minibank.audit.AuditService auditService;

    private TransactionService service;
    private User ayesha;
    private Account source;       // id 9 (owned by Ayesha)
    private Account destination;  // id 3 (owned by someone else)

    @BeforeEach
    void setUp() {
        service = new TransactionService(transactionRepository, accountRepository, userRepository,
                new TransactionProperties(ZoneId.of("Asia/Dhaka")), Clock.fixed(NOW, ZoneOffset.UTC), auditService);

        ayesha = user(7L);
        User rahim = user(8L);
        source = account(9L, SOURCE, ayesha, "1000.00");
        destination = account(3L, DEST, rahim, "50.00");

        lenient().when(userRepository.findById(7L)).thenReturn(Optional.of(ayesha));
        lenient().when(transactionRepository.findByInitiatedByIdAndIdempotencyKey(anyLong(), anyString()))
                .thenReturn(Optional.empty());
        lenient().when(transactionRepository.sumTransfersFrom(anyLong(), any(), any())).thenReturn(BigDecimal.ZERO);
    }

    private void givenTransferAccounts() {
        when(accountRepository.findIdByAccountNumberAndOwnerId(SOURCE, 7L)).thenReturn(Optional.of(9L));
        when(accountRepository.findIdByAccountNumber(DEST)).thenReturn(Optional.of(3L));
        lenient().when(accountRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(source));
        lenient().when(accountRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(destination));
    }

    private static TransferRequest transfer(String amount) {
        return new TransferRequest(SOURCE, DEST, new BigDecimal(amount), "Rent");
    }

    @Test
    void transfer_movesMoneyAndWritesBalancedLedgerEntries() {
        givenTransferAccounts();

        TransactionResult result = service.transfer(AYESHA, transfer("250.00"), KEY);

        assertThat(source.getBalance()).isEqualByComparingTo("750.00");
        assertThat(destination.getBalance()).isEqualByComparingTo("300.00");
        assertThat(result.replayed()).isFalse();
        assertThat(result.transaction().balanceAfter()).isEqualByComparingTo("750.00"); // sender's view

        ArgumentCaptor<BankTransaction> saved = ArgumentCaptor.forClass(BankTransaction.class);
        verify(transactionRepository).save(saved.capture());
        BankTransaction tx = saved.getValue();
        assertThat(tx.getEntries()).hasSize(2);
        BigDecimal debits = sum(tx, EntryDirection.DEBIT);
        BigDecimal credits = sum(tx, EntryDirection.CREDIT);
        assertThat(debits).isEqualByComparingTo(credits).isEqualByComparingTo("250.00");
        assertThat(tx.getIdempotencyKey()).isEqualTo(KEY);
    }

    @Test
    void transfer_locksAccountsInAscendingIdOrderToPreventDeadlocks() {
        givenTransferAccounts();   // source id 9, destination id 3

        service.transfer(AYESHA, transfer("10.00"), KEY);

        InOrder order = inOrder(accountRepository);
        order.verify(accountRepository).findByIdForUpdate(3L);   // lower id first...
        order.verify(accountRepository).findByIdForUpdate(9L);   // ...even though it is the destination
    }

    @Test
    void transfer_refusesWhenBalanceIsTooLow_andChangesNothing() {
        givenTransferAccounts();

        assertThatThrownBy(() -> service.transfer(AYESHA, transfer("1000.01"), KEY))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(source.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(destination.getBalance()).isEqualByComparingTo("50.00");
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void transfer_refusesWhenDailyLimitWouldBeExceeded() {
        givenTransferAccounts();
        ReflectionTestUtils.setField(source, "balance", new BigDecimal("100000.00"));
        when(transactionRepository.sumTransfersFrom(eq(9L), any(), any())).thenReturn(new BigDecimal("49900.00"));

        assertThatThrownBy(() -> service.transfer(AYESHA, transfer("100.01"), KEY))
                .isInstanceOf(TransactionRuleException.class)
                .satisfies(ex -> {
                    BusinessException be = (BusinessException) ex;
                    assertThat(be.getCode()).isEqualTo("DAILY_LIMIT_EXCEEDED");
                    assertThat((BigDecimal) be.getDetails().get("remainingToday")).isEqualByComparingTo("100.00");
                });
    }

    @Test
    void transfer_dailyLimitUsesLocalMidnightInDhaka() {
        givenTransferAccounts();
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);

        service.transfer(AYESHA, transfer("10.00"), KEY);

        verify(transactionRepository).sumTransfersFrom(eq(9L), from.capture(), to.capture());
        // Dhaka is UTC+6: 8 Dec 00:00 local = 7 Dec 18:00 UTC
        assertThat(from.getValue()).isEqualTo(Instant.parse("2026-12-07T18:00:00Z"));
        assertThat(to.getValue()).isEqualTo(Instant.parse("2026-12-08T18:00:00Z"));
    }

    @Test
    void transfer_toSameAccountIsRefusedBeforeAnyLock() {
        assertThatThrownBy(() -> service.transfer(AYESHA, new TransferRequest(SOURCE, SOURCE, BigDecimal.TEN, null), KEY))
                .isInstanceOf(TransactionRuleException.class)
                .extracting("code").isEqualTo("SAME_ACCOUNT_TRANSFER");
        verify(accountRepository, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void transfer_toFrozenAccountIsRefused_withoutRevealingWhy() {
        givenTransferAccounts();
        ReflectionTestUtils.setField(destination, "status", AccountStatus.FROZEN);

        assertThatThrownBy(() -> service.transfer(AYESHA, transfer("10.00"), KEY))
                .isInstanceOf(TransactionRuleException.class)
                .extracting("code").isEqualTo("DESTINATION_ACCOUNT_UNAVAILABLE");
        assertThat(source.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void transfer_fromSomeoneElsesAccountLooksLikeNotFound() {
        when(accountRepository.findIdByAccountNumberAndOwnerId(SOURCE, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(AYESHA, transfer("10.00"), KEY))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void transfer_toUnknownAccountIsRefused() {
        when(accountRepository.findIdByAccountNumberAndOwnerId(SOURCE, 7L)).thenReturn(Optional.of(9L));
        when(accountRepository.findIdByAccountNumber(DEST)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.transfer(AYESHA, transfer("10.00"), KEY))
                .isInstanceOf(TransactionRuleException.class)
                .extracting("code").isEqualTo("DESTINATION_ACCOUNT_NOT_FOUND");
    }

    @Test
    void retryWithSameKeyAndSameRequest_returnsOriginalAndMovesNoMoney() {
        BankTransaction original = BankTransaction.transfer(source, destination, new BigDecimal("250.00"), "Rent",
                ayesha, IdempotencyKey.of(KEY, TransactionType.TRANSFER, SOURCE, DEST, new BigDecimal("250"), "Rent"), NOW);
        when(transactionRepository.findByInitiatedByIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.of(original));

        TransactionResult result = service.transfer(AYESHA, transfer("250.00"), KEY);

        assertThat(result.replayed()).isTrue();
        assertThat(result.transaction().reference()).isEqualTo(original.getReference());
        verify(transactionRepository).lockIdempotencyKey("7:" + KEY);
        verify(accountRepository, never()).findByIdForUpdate(anyLong());
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void sameKeyForADifferentRequest_isRefused() {
        BankTransaction original = BankTransaction.transfer(source, destination, new BigDecimal("250.00"), "Rent",
                ayesha, IdempotencyKey.of(KEY, TransactionType.TRANSFER, SOURCE, DEST, new BigDecimal("250"), "Rent"), NOW);
        when(transactionRepository.findByInitiatedByIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.of(original));

        assertThatThrownBy(() -> service.transfer(AYESHA, transfer("999.00"), KEY))
                .isInstanceOf(TransactionRuleException.class)
                .extracting("code").isEqualTo("IDEMPOTENCY_KEY_REUSED");
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void deposit_creditsOwnAccountAndBalancesAgainstBankCash() {
        when(accountRepository.findIdByAccountNumberAndOwnerId(SOURCE, 7L)).thenReturn(Optional.of(9L));
        when(accountRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(source));

        TransactionResult result = service.deposit(AYESHA, SOURCE, new AmountRequest(new BigDecimal("500.00"), "  "), KEY);

        assertThat(source.getBalance()).isEqualByComparingTo("1500.00");
        assertThat(result.transaction().balanceAfter()).isEqualByComparingTo("1500.00");
        assertThat(result.transaction().description()).isNull(); // blank description is stored as null
        ArgumentCaptor<BankTransaction> saved = ArgumentCaptor.forClass(BankTransaction.class);
        verify(transactionRepository).save(saved.capture());
        assertThat(saved.getValue().getEntries())
                .extracting(LedgerEntry::getLedgerAccount, LedgerEntry::getDirection)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(LedgerAccount.BANK_CASH, EntryDirection.DEBIT),
                        org.assertj.core.groups.Tuple.tuple(LedgerAccount.CUSTOMER, EntryDirection.CREDIT));
    }

    @Test
    void withdraw_refusesFrozenAccount() {
        ReflectionTestUtils.setField(source, "status", AccountStatus.FROZEN);
        when(accountRepository.findIdByAccountNumberAndOwnerId(SOURCE, 7L)).thenReturn(Optional.of(9L));
        when(accountRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(source));

        assertThatThrownBy(() -> service.withdraw(AYESHA, SOURCE, new AmountRequest(BigDecimal.TEN, null), KEY))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo("ACCOUNT_FROZEN");
    }

    @Test
    void disabledUserCannotMoveMoneyEvenWithValidToken() {
        ReflectionTestUtils.setField(ayesha, "status", UserStatus.DISABLED);

        assertThatThrownBy(() -> service.withdraw(AYESHA, SOURCE, new AmountRequest(BigDecimal.TEN, null), KEY))
                .isInstanceOf(UserNotActiveException.class);
        verify(accountRepository, never()).findByIdForUpdate(anyLong());
    }

    // ------------------------------------------------------------------ fixtures

    private static User user(long id) {
        User user = new User("User " + id, "user" + id + "@example.com", "hash", Role.CUSTOMER);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Account account(long id, String number, User owner, String balance) {
        Account account = new Account(number, owner, AccountType.SAVINGS, "BDT", new BigDecimal("50000.00"));
        ReflectionTestUtils.setField(account, "id", id);
        ReflectionTestUtils.setField(account, "balance", new BigDecimal(balance));
        return account;
    }

    private static BigDecimal sum(BankTransaction tx, EntryDirection direction) {
        return tx.getEntries().stream().filter(e -> e.getDirection() == direction)
                .map(LedgerEntry::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
