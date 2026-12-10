package com.minibank.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import java.math.BigDecimal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import com.minibank.account.AccountType;
import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditService;
import com.minibank.transaction.TransactionRuleException;
import com.minibank.transaction.dto.TransferRequest;

/**
 * Atomicity and the database's own safety nets, against real PostgreSQL.
 */
class TransactionIntegrityIT extends AbstractIntegrationTest {

    /** A real AuditService that individual tests can make fail on purpose. */
    @MockitoSpyBean AuditService auditService;
    @Autowired TransactionTemplate transactionTemplate;

    @AfterEach
    void resetSpy() {
        reset(auditService);
    }

    private TransferRequest transfer(Customer from, Customer to, String amount) {
        return new TransferRequest(from.account(), to.account(), new BigDecimal(amount), "IT");
    }

    private int transactionCount(Customer customer) {
        return jdbc.queryForObject("""
                select count(*) from transactions t join accounts a
                  on a.id = t.source_account_id or a.id = t.destination_account_id
                where a.account_number = ?""", Integer.class, customer.account());
    }

    @Test
    void ifAnyStepFailsAfterTheBalancesChangedNothingIsSaved() {
        Customer alice = newCustomer(AccountType.SAVINGS, "500.00");
        Customer bob = newCustomer(AccountType.SAVINGS, null);
        int before = transactionCount(alice);
        // The audit write is the LAST step of a transfer, after both balances changed in memory
        doThrow(new IllegalStateException("audit database unavailable"))
                .when(auditService).record(argThat(event -> event.action() == AuditAction.TRANSFER));

        assertThatThrownBy(() -> transactionService.transfer(alice.user(), transfer(alice, bob, "200.00"), key()))
                .hasMessageContaining("audit database unavailable");

        assertThat(balanceOf(alice.account())).isEqualByComparingTo("500.00");
        assertThat(balanceOf(bob.account())).isEqualByComparingTo("0.00");
        assertThat(transactionCount(alice)).isEqualTo(before);   // no transaction row, no ledger entries
    }

    @Test
    void dailyLimitIsEnforcedFromRealTransactionHistory() {
        Customer alice = newCustomer(AccountType.SAVINGS, "60000.00");   // savings limit: 50,000/day
        Customer bob = newCustomer(AccountType.SAVINGS, null);

        transactionService.transfer(alice.user(), transfer(alice, bob, "30000.00"), key());
        transactionService.transfer(alice.user(), transfer(alice, bob, "20000.00"), key());

        assertThatThrownBy(() -> transactionService.transfer(alice.user(), transfer(alice, bob, "0.01"), key()))
                .isInstanceOf(TransactionRuleException.class)
                .extracting("code").isEqualTo("DAILY_LIMIT_EXCEEDED");
        assertThat(balanceOf(alice.account())).isEqualByComparingTo("10000.00");
    }

    @Test
    void databaseRejectsAnUnbalancedLedgerAtCommit() {
        Customer alice = newCustomer(AccountType.SAVINGS, "10.00");
        Long transactionId = jdbc.queryForObject("""
                select max(t.id) from transactions t join accounts a on a.id = t.destination_account_id
                where a.account_number = ?""", Long.class, alice.account());

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> jdbc.update("""
                insert into ledger_entries (transaction_id, ledger_account, direction, amount, created_at)
                values (?, 'BANK_CASH', 'DEBIT', 1.00, now())""", transactionId)))
                .hasStackTraceContaining("Unbalanced ledger");
    }

    @Test
    void postedRecordsCannotBeChangedOrDeleted() {
        newCustomer(AccountType.SAVINGS, "10.00");

        assertThatThrownBy(() -> jdbc.update("update transactions set amount = amount + 1"))
                .hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("delete from ledger_entries"))
                .hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("update audit_logs set outcome = 'SUCCESS'"))
                .hasStackTraceContaining("append-only");
    }

    @Test
    void balanceCanNeverBeNegativeEvenWithDirectSql() {
        Customer alice = newCustomer(AccountType.SAVINGS, null);

        assertThatThrownBy(() -> jdbc.update("update accounts set balance = -0.01 where account_number = ?", alice.account()))
                .hasStackTraceContaining("ck_accounts_balance_non_negative");
    }
}
