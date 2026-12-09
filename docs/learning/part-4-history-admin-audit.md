# Part 4: History, admin tools and the audit log

## What was built
- `GET /accounts/{n}/transactions` (paginated history with a date filter) and `GET /accounts/{n}/mini-statement`
- Admin: search accounts, freeze/unfreeze, disable/enable users, search all transactions, search the audit log
- `audit_logs` table (migration V4), append-only like the ledger
- `scripts/smoke-test.ps1`: 29 end-to-end checks of customer and admin flows

## Concepts to be able to explain in an interview

### 1. Statements come from the ledger
Each ledger entry already stores the direction and `balance_after`, so a statement is a simple indexed read: no running-sum calculation, and the balance on every line is the one actually recorded when the money moved.

### 2. N+1 queries, and how to avoid them
Loading 20 ledger entries and then touching `entry.getTransaction().getSourceAccount()` lazily runs 1 + 20 × 3 queries. Fixes used here:
- `join fetch` in JPQL (`LedgerEntryRepository`), with a separate `countQuery` for pagination;
- `@EntityGraph(attributePaths = ...)` on a repository method (admin searches).

Turn on `logging.level.org.hibernate.SQL=debug` and count the SELECTs to see the difference.

### 3. Dynamic filters with JPA Specifications
Admin searches have up to six optional filters. Instead of 2⁶ repository methods or string-built SQL (an SQL injection risk), a `Specification` adds one `Predicate` per supplied filter. The values are always bound as parameters.

### 4. Dates and time zones
People ask for "1–7 December", inclusive, in Dhaka time. The database stores UTC instants. `DateRange` converts this to `[1 Dec 00:00 Dhaka, 8 Dec 00:00 Dhaka)` as instants. A half-open range never double-counts midnight.

### 5. Audit logging and transactions
| Situation | Where it's recorded | Why |
|---|---|---|
| Action succeeded | inside the service's `@Transactional` | Atomic with the action: no money movement without an audit row |
| Business rule rejected it | controller → `AuditService.recordFailures`, after rollback | Rows written inside the rolled-back transaction would vanish |
| Failed login | inside `login`, which has `noRollbackFor = InvalidCredentialsException` | The transaction commits the audit row even though the method throws |

Why not `Propagation.REQUIRES_NEW` for failures? It suspends the outer transaction and borrows a **second** database connection while the first is still held. Under load, with a pool of 10 connections, 10 threads each holding one connection and waiting for a second means none can proceed: a connection-pool deadlock.

### 6. Freezing safely
`freeze` uses `SELECT … FOR UPDATE`. If a transfer has locked the account, the freeze waits for it to commit. After the freeze commits, every transfer that locks the row sees `FROZEN`. There is no window where a transfer checks "active" while a freeze is half-done.

### 7. Disabling users vs. JWTs
JWTs are stateless: the server can't "delete" one. Options are short expiry (used here, 30 minutes), re-checking the user in the database for sensitive actions (used here for money movement), or a token deny-list (Redis). Knowing these trade-offs is a common interview question.

## Exercises
1. Add `GET /accounts/{n}/statement.csv` that streams the history as CSV.
2. Add an `@Scheduled` job that flags accounts with more than 5 FAILURE audit rows in 10 minutes.
3. Let admins reverse a transfer (new REVERSAL transaction, audited).
4. Turn on SQL logging and measure how many queries the mini statement uses. Then remove the `join fetch` and compare.

## Interview questions
- Why is the audit log append-only, and how is that enforced?
- Why does a customer get 404, not 403, for someone else's statement?
- What is the N+1 problem, and how do you detect it?
- Why use a mandatory `reason` on admin actions?
