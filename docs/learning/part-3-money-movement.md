# Part 3: Moving money correctly

## What was built
- `POST /accounts/{n}/deposit`, `POST /accounts/{n}/withdraw`, `POST /transfers`, `GET /transactions/{reference}`
- Tables `transactions` and `ledger_entries` (migration V3) with database-enforced rules
- `TransactionService`: idempotency → authorization → locking → rules → posting, in one database transaction

## Concepts to be able to explain in an interview

### 1. ACID and `@Transactional`
A database transaction groups several SQL statements into one unit:
- **Atomicity**: all statements are saved, or none are. If the destination is frozen after the source was debited in memory, the exception makes Spring roll everything back.
- **Consistency**: constraints (`balance >= 0`, debits = credits) hold before and after.
- **Isolation**: concurrent transactions don't see each other's half-done work.
- **Durability**: after COMMIT the data survives a crash.

`@Transactional` on a Spring bean method opens a transaction before the method and commits after it (or rolls back on a `RuntimeException`). It only works when the method is called *through the Spring proxy*, i.e. from another bean, not from `this.someMethod()` inside the same class.

### 2. The lost-update / overdraft race
Two withdrawals of 800 from a balance of 1000, running at the same time:
```
T1: read balance 1000 → 1000 >= 800 ✓
T2: read balance 1000 → 1000 >= 800 ✓
T1: write 200
T2: write 200     ← 1600 paid out, balance shows 200
```
**Pessimistic locking** fixes this: `SELECT … FOR UPDATE` (`@Lock(PESSIMISTIC_WRITE)`) makes T2 *wait* at the read until T1 commits, then T2 reads 200 and is refused.
`scripts/concurrency-check.ps1` proves it: 60 parallel transfers of 25 from 1000 → exactly 40 succeed.

Why not optimistic locking (`@Version`) alone? It also prevents the lost update, but by *failing* the loser with an exception, so the client must retry. For hot accounts under contention, waiting for a lock is simpler and fairer. The account still has `@Version` as a second safety net.

### 3. Deadlocks and lock ordering
Transfer A→B locks A then B; at the same time B→A locks B then A. Each waits for the other forever. PostgreSQL detects this and kills one (error 40P01).
**Fix:** always lock in the same global order: ascending account id. Then both requests try to lock the lower id first; one waits, nothing cycles. Tested with 40 crossing transfers.

### 4. Double-entry bookkeeping
Every transaction has entries whose DEBIT total equals CREDIT total. Money moves, it's never created. A deposit needs a counterpart, so the bank's **cash** account is debited. Benefits:
- An account's balance can be **recomputed** from its ledger entries (reconciliation). The query is in the Part 3 verification notes.
- A bug that changes one side only is caught by the deferred trigger `trg_ledger_entries_balanced` at COMMIT.

**Append-only**: a posted transaction is never edited. Corrections are new reversing transactions. The database refuses UPDATE/DELETE through a trigger, even from a buggy app.

### 5. Idempotency
Clients retry after timeouts. Without protection, a retry is a second payment.
- The client sends `Idempotency-Key: <uuid>`.
- The server stores the key with the transaction (unique per user).
- A retry finds the stored transaction and returns it: `Idempotent-Replayed: true`.
- A **request fingerprint** (SHA-256 of type, accounts, amount, description) detects the same key reused for a different request → 422.
- Concurrency: two copies arriving at the same instant would both see "no transaction yet". A **PostgreSQL advisory lock** on `user:key` makes the second copy wait until the first commits. The unique index is the final guarantee.

### 6. Daily limits and time zones
"Today" means local midnight in Dhaka, not UTC midnight (06:00 in Dhaka). Timestamps are stored in UTC; the day boundaries are computed in `Asia/Dhaka` and converted to `Instant`s for the query. The sum is reliable because the source account is locked, so no other transfer from it can commit in between.

### 7. Money as `BigDecimal`
`0.1 + 0.2 != 0.3` in `double`. `BigDecimal` is exact. Compare with `compareTo`, not `equals` (`2.0` vs `2.00` are not `equals`). `@Digits(fraction = 2)` refuses amounts like 10.005 instead of rounding silently.

## Verification performed
- 52 unit tests (`TransactionServiceTest` covers lock order with Mockito `InOrder`, limits, replay, key reuse, frozen destination, disabled user)
- `scripts/concurrency-check.ps1` against PostgreSQL 18: 8/8 checks passed
- SQL checks: total debits = total credits; every account balance = its ledger sum; UPDATE/DELETE/unbalanced insert rejected by triggers

## Exercises
1. Remove the `sorted()` in `lockInIdOrder` and run the concurrency script. What error appears, and how often?
2. Add a `REVERSAL` transaction type that books the opposite entries of an existing transfer (admin only).
3. Write the SQL that lists, per account, how much is left of today's daily limit.
4. What happens if the client sends the same Idempotency-Key a week later? Should keys expire? Design it.

## Interview questions
- Why lock in id order instead of by account number? (Any total order works; ids are stable and already indexed.)
- Why is the idempotency check done *before* the authorization and balance checks?
- What isolation level does PostgreSQL use by default, and why is it enough here? (READ COMMITTED; the row locks provide the serialization we need.)
- Why does a recipient see their own `balanceAfter` but not the sender's?
