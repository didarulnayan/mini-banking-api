# Part 2: Accounts and ownership

## What was built
- Migration V2 (`accounts`), savings and current accounts, open/list/view/close
- Account numbers: 13 random digits from `SecureRandom` + a Luhn check digit
- Per-customer account limit, enforced under concurrency

## Concepts to be able to explain in an interview

### 1. Money types
`NUMERIC(19,2)` in the database, `BigDecimal` in Java. Never `double`: `0.1 + 0.2 = 0.30000000000000004`. Compare with `compareTo`, not `equals`.

### 2. Constraints in the database, not only in Java
`CHECK (balance >= 0)`, the status list, the account-number format, and "closed_at is set exactly when CLOSED". If a bug or a manual SQL statement tries to break a rule, the database refuses.

### 3. IDOR (Insecure Direct Object Reference)
`GET /accounts/1234…` must not show someone else's account just because they guessed the number. Ownership is part of the query: `WHERE account_number = ? AND user_id = ?`. The response is **404, not 403**, so an attacker can't even confirm the account exists.

### 4. Race conditions in "check, then act"
"Count my accounts, then insert one if below 5": two parallel requests can both count 4. Fix: lock the user's row first (`SELECT … FOR UPDATE`), so the second request waits and then counts 5.

### 5. Rich domain model
`Account.close()` itself checks "not frozen, balance is zero". There is no `setBalance` or `setStatus`; you can only call methods that keep the object valid.

### 6. Random, check-digit account numbers
Sequential ids leak business volume and are guessable. The Luhn check digit catches most typing mistakes (one wrong digit, two swapped digits) before any database lookup.

## Interview questions
- Why return 404 instead of 403 for another customer's account?
- What is optimistic vs. pessimistic locking? Where does this project use each?
- Why model "close account" as `POST /accounts/{n}/close` rather than `PATCH {status: CLOSED}`?
