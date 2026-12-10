package com.minibank.it;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.minibank.account.AccountType;
import com.minibank.common.exception.BusinessException;
import com.minibank.transaction.TransactionResult;
import com.minibank.transaction.dto.TransferRequest;

/**
 * Real threads, real PostgreSQL row locks. These are the tests that would fail if
 * {@code SELECT ... FOR UPDATE}, the lock ordering or the idempotency lock were removed.
 */
class TransferConcurrencyIT extends AbstractIntegrationTest {

    private static final int THREADS = 16;

    /** Outcome of one concurrent call: the result, or the business error code. */
    private record Outcome(TransactionResult result, String errorCode) {
    }

    /** Starts all tasks at the same instant (a start gate) and waits for every one to finish. */
    private List<Outcome> runConcurrently(List<Callable<TransactionResult>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1);
        try {
            List<Future<Outcome>> futures = new ArrayList<>();
            for (Callable<TransactionResult> task : tasks) {
                futures.add(pool.submit(() -> {
                    startGate.await();
                    try {
                        return new Outcome(task.call(), null);
                    } catch (BusinessException rejected) {
                        return new Outcome(null, rejected.getCode());
                    }
                }));
            }
            startGate.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<Outcome> future : futures) {
                outcomes.add(future.get(60, TimeUnit.SECONDS)); // any other exception fails the test
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<TransactionResult> transfer(Customer from, Customer to, String amount, String idempotencyKey) {
        return () -> transactionService.transfer(from.user(),
                new TransferRequest(from.account(), to.account(), new BigDecimal(amount), null), idempotencyKey);
    }

    @Test
    void parallelTransfersCanNeverOverdrawAnAccount() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, "1000.00");
        Customer bob = newCustomer(AccountType.SAVINGS, null);

        List<Callable<TransactionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            tasks.add(transfer(alice, bob, "30.00", key()));   // 50 x 30 = 1500 > 1000
        }
        List<Outcome> outcomes = runConcurrently(tasks);

        long succeeded = outcomes.stream().filter(o -> o.result() != null).count();
        long refused = outcomes.stream().filter(o -> "INSUFFICIENT_FUNDS".equals(o.errorCode())).count();
        assertThat(succeeded).isEqualTo(33);                   // 33 x 30 = 990
        assertThat(refused).isEqualTo(17);
        assertThat(balanceOf(alice.account())).isEqualByComparingTo("10.00");
        assertThat(balanceOf(bob.account())).isEqualByComparingTo("990.00");
    }

    @Test
    void transfersInOppositeDirectionsDoNotDeadlock() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, "500.00");
        Customer bob = newCustomer(AccountType.SAVINGS, "500.00");

        List<Callable<TransactionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            tasks.add(transfer(alice, bob, "7.00", key()));
            tasks.add(transfer(bob, alice, "7.00", key()));
        }
        List<Outcome> outcomes = runConcurrently(tasks);

        assertThat(outcomes).allSatisfy(o -> assertThat(o.result()).isNotNull());
        assertThat(balanceOf(alice.account())).isEqualByComparingTo("500.00");
        assertThat(balanceOf(bob.account())).isEqualByComparingTo("500.00");
    }

    @Test
    void simultaneousRetriesWithOneIdempotencyKeyMoveMoneyOnce() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, "100.00");
        Customer bob = newCustomer(AccountType.SAVINGS, null);
        String sharedKey = key();

        List<Callable<TransactionResult>> tasks = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            tasks.add(transfer(alice, bob, "40.00", sharedKey));
        }
        List<Outcome> outcomes = runConcurrently(tasks);

        assertThat(outcomes).allSatisfy(o -> assertThat(o.result()).isNotNull());
        assertThat(outcomes.stream().filter(o -> !o.result().replayed()).count()).isEqualTo(1);
        assertThat(outcomes.stream().map(o -> o.result().transaction().reference()).distinct().count()).isEqualTo(1);
        assertThat(balanceOf(alice.account())).isEqualByComparingTo("60.00");
        assertThat(balanceOf(bob.account())).isEqualByComparingTo("40.00");
    }

    @Test
    void afterAllThatTheBooksStillBalance() throws Exception {
        parallelTransfersCanNeverOverdrawAnAccount();

        BigDecimal debits = jdbc.queryForObject(
                "select coalesce(sum(amount), 0) from ledger_entries where direction = 'DEBIT'", BigDecimal.class);
        BigDecimal credits = jdbc.queryForObject(
                "select coalesce(sum(amount), 0) from ledger_entries where direction = 'CREDIT'", BigDecimal.class);
        Integer mismatchedAccounts = jdbc.queryForObject("""
                select count(*) from (
                  select a.id from accounts a left join ledger_entries e on e.account_id = a.id
                  group by a.id, a.balance
                  having a.balance <> coalesce(sum(case when e.direction = 'CREDIT' then e.amount else -e.amount end), 0)
                ) m""", Integer.class);

        assertThat(debits).isEqualByComparingTo(credits);
        assertThat(mismatchedAccounts).isZero();
    }
}
