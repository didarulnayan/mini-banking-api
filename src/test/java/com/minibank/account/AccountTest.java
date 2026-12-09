package com.minibank.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.minibank.user.Role;
import com.minibank.user.User;

/** Plain unit tests of the entity's own rules. No Spring, no database. */
class AccountTest {

    private static final Instant NOW = Instant.parse("2026-12-08T10:00:00Z");

    private static Account newAccount() {
        User owner = new User("Ayesha", "ayesha@example.com", "hash", Role.CUSTOMER);
        return new Account("1234567890128", owner, AccountType.SAVINGS, "BDT", new BigDecimal("50000"));
    }

    @Test
    void newAccountStartsActiveWithZeroBalanceAtTwoDecimals() {
        Account account = newAccount();

        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getBalance()).isEqualByComparingTo("0");
        assertThat(account.getBalance().scale()).isEqualTo(2);
        assertThat(account.getDailyTransferLimit()).isEqualTo(new BigDecimal("50000.00"));
    }

    @Test
    void closesWhenBalanceIsZero() {
        Account account = newAccount();

        account.close(NOW);

        assertThat(account.getStatus()).isEqualTo(AccountStatus.CLOSED);
        assertThat(account.getClosedAt()).isEqualTo(NOW);
    }

    @Test
    void refusesToCloseWhileMoneyRemains() {
        Account account = newAccount();
        ReflectionTestUtils.setField(account, "balance", new BigDecimal("0.01"));

        assertThatThrownBy(() -> account.close(NOW))
                .isInstanceOf(AccountStateException.class)
                .extracting("code").isEqualTo("ACCOUNT_BALANCE_NOT_ZERO");
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void refusesToCloseTwice() {
        Account account = newAccount();
        account.close(NOW);

        assertThatThrownBy(() -> account.close(NOW))
                .isInstanceOf(AccountStateException.class)
                .extracting("code").isEqualTo("ACCOUNT_CLOSED");
    }

    @Test
    void creditAndDebitChangeTheBalanceExactly() {
        Account account = newAccount();

        account.credit(new BigDecimal("100.10"));
        account.debit(new BigDecimal("0.20"));

        assertThat(account.getBalance()).isEqualTo(new BigDecimal("99.90"));
    }

    @Test
    void debitRefusesToGoBelowZero() {
        Account account = newAccount();
        account.credit(new BigDecimal("10.00"));

        assertThatThrownBy(() -> account.debit(new BigDecimal("10.01")))
                .isInstanceOf(InsufficientFundsException.class);
        assertThat(account.getBalance()).isEqualByComparingTo("10.00");

        account.debit(new BigDecimal("10.00"));   // exactly the balance is allowed
        assertThat(account.getBalance()).isEqualByComparingTo("0");
    }

    @Test
    void noMoneyMovesOnAFrozenOrClosedAccount() {
        Account frozen = newAccount();
        ReflectionTestUtils.setField(frozen, "status", AccountStatus.FROZEN);
        Account closed = newAccount();
        closed.close(NOW);

        assertThatThrownBy(() -> frozen.credit(BigDecimal.ONE)).extracting("code").isEqualTo("ACCOUNT_FROZEN");
        assertThatThrownBy(() -> closed.credit(BigDecimal.ONE)).extracting("code").isEqualTo("ACCOUNT_CLOSED");
    }

    @Test
    void rejectsZeroNegativeAndThreeDecimalAmounts() {
        Account account = newAccount();

        assertThatThrownBy(() -> account.credit(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> account.credit(new BigDecimal("-1"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> account.credit(new BigDecimal("0.001"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesToCloseAFrozenAccount() {
        Account account = newAccount();
        ReflectionTestUtils.setField(account, "status", AccountStatus.FROZEN); // Part 4 adds freeze()

        assertThatThrownBy(() -> account.close(NOW))
                .isInstanceOf(AccountStateException.class)
                .extracting("code").isEqualTo("ACCOUNT_FROZEN");
    }
}
