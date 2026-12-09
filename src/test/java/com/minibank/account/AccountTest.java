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
    void refusesToCloseAFrozenAccount() {
        Account account = newAccount();
        ReflectionTestUtils.setField(account, "status", AccountStatus.FROZEN); // Part 4 adds freeze()

        assertThatThrownBy(() -> account.close(NOW))
                .isInstanceOf(AccountStateException.class)
                .extracting("code").isEqualTo("ACCOUNT_FROZEN");
    }
}
