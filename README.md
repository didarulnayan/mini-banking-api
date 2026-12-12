# Mini Banking REST API

[![CI](https://github.com/didarulnayan/mini-banking-api/actions/workflows/ci.yml/badge.svg)](https://github.com/didarulnayan/mini-banking-api/actions/workflows/ci.yml)

A banking backend built with **Java 25** and **Spring Boot 4**: JWT authentication, customer and admin roles, savings/current accounts, ACID money transfers with pessimistic locking, a double-entry ledger, idempotent requests, daily transfer limits, statements, admin tools and a tamper-proof audit log, plus a **React web app** for customers and administrators ([frontend/](frontend/README.md)).

> **Status:** all 5 parts done: identity and security, accounts, money movement, history/admin/audit, and quality (integration and concurrency tests, Docker, CI). See the [roadmap](#roadmap).

## Features

- Customer registration with validation and **BCrypt** password hashing
- Login that returns a signed **JWT** (HS256, 30-minute expiry)
- **Role-based access**: `CUSTOMER` and `ADMIN`; `/api/v1/admin/**` is admin-only
- First admin created from environment variables (no hard-coded credentials)
- **Savings and current accounts** with 13-digit random account numbers protected by a **Luhn check digit**
- **Ownership verification** built into every account query; another customer's account is indistinguishable from a non-existent one
- Bank policy in configuration: currency, daily transfer limit per account type, max open accounts per customer (enforced safely under concurrency)
- Close an account only when its balance is zero and it isn't frozen
- **Deposit, withdraw and transfer**, each one atomic database transaction (all or nothing)
- **Pessimistic locking** (`SELECT … FOR UPDATE`) in ascending id order: no lost updates, no overdrafts under concurrency, no deadlocks
- **Double-entry ledger**: every transaction writes balanced DEBIT/CREDIT entries, enforced by a database trigger at commit; posted records are append-only
- **Idempotency keys** on every money movement: a retried request never moves money twice
- **Daily transfer limit** per account, reset at local midnight in the bank's time zone (`Asia/Dhaka`)
- **Transaction history** (paginated, date filter) and **mini statement**, read from the ledger with the running balance on every line
- **Admin tools**: search users, accounts and all transactions; freeze/unfreeze accounts; disable/enable users (a reason is mandatory)
- **Audit log** of logins (including failed ones), account changes, money movements (including rejected ones) and admin actions; append-only in the database
- Money stored as `NUMERIC(19,2)` / `BigDecimal`, guarded by database CHECK constraints
- Database schema versioned with **Flyway**
- Consistent JSON errors (RFC 7807 `ProblemDetail`) with a stable `code` on every response
- Interactive API docs with **Swagger UI**

## Tech stack

| Layer | Technology |
|---|---|
| Language / runtime | Java 25 (Eclipse Temurin) |
| Framework | Spring Boot 4.2 (Web MVC, Validation) |
| Security | Spring Security 7, OAuth2 Resource Server (JWT), BCrypt |
| Persistence | PostgreSQL 18, Spring Data JPA (Hibernate), Flyway |
| API docs | springdoc-openapi (Swagger UI) |
| Tests | JUnit 5, Mockito, AssertJ, MockMvc, Testcontainers (embedded PostgreSQL fallback), JaCoCo |
| Build | Maven (wrapper included) |
| Web app | React 19, TypeScript, Vite, React Router, TanStack Query, Vitest |
| Delivery | Docker (multi-stage, non-root), Docker Compose, nginx, GitHub Actions |

## Architecture

```mermaid
flowchart LR
    Client["Client<br/>(Swagger UI / Postman)"] -->|HTTP + JSON| Filter
    subgraph App["Spring Boot application"]
        Filter["Security filter chain<br/>verifies JWT, checks role"] --> Controller
        Controller["Controllers<br/>HTTP + validation"] --> Service["Services<br/>business rules, @Transactional"]
        Service --> Repository["Repositories<br/>Spring Data JPA"]
    end
    Repository -->|SQL| DB[("PostgreSQL")]
    Flyway["Flyway migrations"] -->|creates schema| DB
```

Request flow for a protected endpoint:

```mermaid
sequenceDiagram
    participant C as Client
    participant S as Security filters
    participant UC as UserController
    participant US as UserService
    participant DB as PostgreSQL
    C->>S: GET /api/v1/users/me<br/>Authorization: Bearer <JWT>
    S->>S: verify signature, expiry, issuer
    alt token invalid or missing
        S-->>C: 401 Unauthorized
    else token valid
        S->>UC: request + verified Jwt (sub = user id)
        UC->>US: getProfile(userId)
        US->>DB: SELECT * FROM users WHERE id = ?
        DB-->>US: row
        US-->>UC: UserResponse (no password hash)
        UC-->>C: 200 OK + JSON
    end
```

A transfer, step by step (one database transaction; any exception rolls all of it back):

```mermaid
sequenceDiagram
    participant C as Client
    participant TS as TransactionService
    participant DB as PostgreSQL
    C->>TS: POST /api/v1/transfers<br/>Idempotency-Key: k1
    TS->>DB: BEGIN
    TS->>DB: pg_advisory_xact_lock(user + k1)
    TS->>DB: SELECT transaction WHERE key = k1
    alt key already used
        TS-->>C: original result (Idempotent-Replayed: true)
    else new request
        TS->>DB: SELECT … FOR UPDATE (lower account id first)
        TS->>DB: SELECT … FOR UPDATE (higher account id)
        TS->>TS: check status, currency, daily limit, balance
        TS->>DB: UPDATE both balances
        TS->>DB: INSERT transaction + DEBIT and CREDIT ledger entries
        TS->>DB: COMMIT (trigger checks debits = credits)
        TS-->>C: 201 Created + Location
    end
```

## Data model

```mermaid
erDiagram
    users ||--o{ accounts : owns
    users {
        bigint id PK
        varchar full_name
        varchar email UK "stored lower-case"
        varchar password_hash "BCrypt"
        varchar role "CUSTOMER | ADMIN"
        varchar status "ACTIVE | DISABLED"
        timestamptz created_at
        timestamptz updated_at
    }
    accounts {
        bigint id PK
        varchar account_number UK "13 digits, Luhn"
        bigint user_id FK
        varchar account_type "SAVINGS | CURRENT"
        varchar currency "ISO 4217, e.g. BDT"
        numeric balance "NUMERIC(19,2), >= 0"
        numeric daily_transfer_limit "NUMERIC(19,2), > 0"
        varchar status "ACTIVE | FROZEN | CLOSED"
        bigint version "optimistic lock"
        timestamptz created_at
        timestamptz updated_at
        timestamptz closed_at "set only when CLOSED"
    }
    accounts ||--o{ transactions : "source / destination"
    users ||--o{ transactions : initiates
    transactions ||--|{ ledger_entries : "2+ balanced entries"
    accounts ||--o{ ledger_entries : "customer side"
    users ||--o{ audit_logs : "actor"
    transactions {
        bigint id PK
        uuid reference UK "public id"
        varchar type "DEPOSIT | WITHDRAWAL | TRANSFER"
        numeric amount "> 0"
        varchar currency
        bigint source_account_id FK "null for deposits"
        bigint destination_account_id FK "null for withdrawals"
        varchar description
        bigint initiated_by FK
        varchar idempotency_key "unique per user"
        varchar request_hash "SHA-256 of the request"
        timestamptz created_at
    }
    ledger_entries {
        bigint id PK
        bigint transaction_id FK
        varchar ledger_account "CUSTOMER | BANK_CASH"
        bigint account_id FK "set for CUSTOMER"
        varchar direction "DEBIT | CREDIT"
        numeric amount "> 0"
        numeric balance_after "account balance after posting"
        timestamptz created_at
    }
    audit_logs {
        bigint id PK
        timestamptz occurred_at
        bigint actor_user_id FK "null if anonymous"
        varchar action "e.g. TRANSFER, ACCOUNT_FROZEN"
        varchar outcome "SUCCESS | FAILURE"
        varchar target_type "USER | ACCOUNT | TRANSACTION"
        varchar target_id
        varchar client_ip
        text details "small JSON object"
    }
```

How each operation is booked (for a customer account, CREDIT = money in):

| Operation | DEBIT | CREDIT |
|---|---|---|
| Deposit | bank cash | customer account |
| Withdrawal | customer account | bank cash |
| Transfer | source account | destination account |

## Project structure

```
src/main/java/com/minibank
├── MiniBankingApiApplication.java   entry point
├── account/      Account entity, repository, service, controller, number generator, DTOs
├── admin/        admin-only endpoints (users, accounts, transactions, audit log)
├── audit/        AuditLog entity, AuditService (success in-transaction, failures after rollback), search
├── auth/         register + login (controller, service, DTOs)
├── common/       shared DTOs (PageResponse, ReasonRequest), DateRange, exception handling
├── config/       Clock and OpenAPI configuration
├── security/     SecurityConfig, JWT encoder/decoder, TokenService, CurrentUser
├── transaction/  BankTransaction + LedgerEntry, TransactionService (locking, limits, idempotency), statements
└── user/         User entity, repository, service, /users/me, admin bootstrap
src/main/resources
├── application.yml
└── db/migration/ V1 users, V2 accounts, V3 transactions + ledger (balance and append-only triggers), V4 audit log
src/test/java/com/minibank
├── …/*Test.java   unit tests
└── it/            integration tests (*IT) + TestDatabase (Testcontainers or embedded PostgreSQL)
Dockerfile, docker-compose.yml, .github/workflows/ci.yml
scripts/
├── setup-dev-database.ps1   creates the PostgreSQL role and database from .env
├── wait-for-app.ps1         waits until the API answers
├── smoke-test.ps1           end-to-end check of customer and admin flows
└── concurrency-check.ps1    fires parallel requests to prove locking and idempotency
```

## Getting started

Two ways to run it: **Docker Compose** (nothing to install except Docker) or **locally** with a JDK and PostgreSQL.

### Option A: Docker Compose
```powershell
Copy-Item .env.example .env      # then fill in DB_PASSWORD and JWT_SECRET (see step 1 below)
docker compose up --build
```
The web app runs at **http://localhost:3000** and the API docs at **http://localhost:8080/swagger-ui.html**; PostgreSQL is published on `localhost:5433` (not 5432, so it doesn't clash with a local install). `docker compose down -v` removes everything, including the data volume.

### Option B: Local (Windows)

#### Prerequisites
- JDK 25 (`java -version`)
- PostgreSQL 18 with Command Line Tools (`psql --version`)
- Git

#### 1. Configure secrets
```powershell
Copy-Item .env.example .env
```
Edit `.env` and replace every placeholder. Generate random values with:
```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```
`.env` is git-ignored. Never commit it.

#### 2. Create the database and app user
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\setup-dev-database.ps1
```
It asks for your PostgreSQL superuser (`postgres`) password once, then creates a non-superuser role and a database owned by it.

#### 3. Run
```powershell
.\mvnw.cmd spring-boot:run
```
Flyway creates the tables on first start. Open **http://localhost:8080/swagger-ui.html**.

#### 4. Run the web app (optional)
Needs Node.js 22 or newer. In a second terminal:
```powershell
cd frontend
npm install
npm run dev
```
Open **http://localhost:5173**. Vite forwards `/api` calls to the API on 8080. To get two demo customers with accounts and transactions, run `powershell -ExecutionPolicy Bypass -File .\scripts\seed-demo.ps1` (the demo sign-ins are listed at the top of that script). See [frontend/README.md](frontend/README.md) for the design and architecture.

## Tests

```powershell
.\mvnw.cmd test      # 66 unit tests, no database, a few seconds
.\mvnw.cmd verify    # + 19 integration tests against real PostgreSQL, coverage report and gate
```

| Kind | Naming | What it covers |
|---|---|---|
| Unit (Surefire) | `*Test` | Business rules with Mockito: lock order, limits, idempotency, freezing, audit, validation of money |
| Integration (Failsafe) | `*IT` | Full Spring context + PostgreSQL 18: concurrency (overdraft race, crossing transfers, duplicate retries), rollback on failure, database triggers and constraints, HTTP security (401/403/404), admin flows |
| Scripts (running app) | `scripts/*.ps1` | End-to-end smoke test and HTTP-level concurrency attack |

Integration tests start PostgreSQL in Docker with **Testcontainers** when Docker is available, and otherwise use an **embedded PostgreSQL 18** binary, so they also run on machines without Docker. Set `TEST_DATABASE=embedded` to force the embedded one. Coverage: `target/site/jacoco/index.html`; the build fails below 80% line coverage.

## Continuous integration

`.github/workflows/ci.yml` runs on every push to `main` and every pull request:

1. **Build and test**: `mvnw verify` on JDK 25 (unit + integration tests with Testcontainers, coverage gate); test and coverage reports are uploaded as artifacts.
2. **Web app**: type check, unit and component tests (Vitest) and a production build.
3. **Docker end to end**: builds the images, starts `docker compose` with throwaway secrets generated for the run, runs `smoke-test.ps1` and `concurrency-check.ps1` against the containers, and checks that nginx serves the web app and proxies the API.

## Environment variables

| Variable | Required | Purpose |
|---|---|---|
| `DB_URL` | no (defaults to `jdbc:postgresql://localhost:5432/minibank`) | JDBC URL |
| `DB_USERNAME` | no (defaults to `minibank_app`) | Database user |
| `DB_PASSWORD` | **yes** | Database password |
| `JWT_SECRET` | **yes** | Base64 key, ≥ 32 bytes decoded |
| `JWT_EXPIRATION` | no (defaults to `30m`) | Token lifetime |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | no | Creates the first admin on startup; the password must be at least 12 characters or the app refuses to start |
| `PORT` | no (defaults to `8080`) | HTTP port; hosting platforms set this |
| `FORWARD_HEADERS_STRATEGY` | no (defaults to `none`) | Set to `framework` behind a hosting proxy, so the audit log and rate limiter see client IPs instead of the proxy's (trade-off in docs/deployment.md) |
| `SWAGGER_ENABLED` | no (defaults to `true`) | `false` hides Swagger UI and the OpenAPI document |
| `LOGIN_MAX_FAILURES_PER_EMAIL`, `LOGIN_MAX_FAILURES_PER_IP`, `LOGIN_RATE_LIMIT_WINDOW` | no (defaults `5`, `20`, `15m`) | Failed sign-ins allowed before sign-in is paused with `429` |

**Deploying:** see [docs/deployment.md](docs/deployment.md): web app on Vercel, API on Render ([`render.yaml`](render.yaml)), PostgreSQL on Neon.

## API (v1)

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/v1/auth/register` | public | Register a customer → `201` |
| POST | `/api/v1/auth/login` | public | Get a JWT |
| GET | `/api/v1/users/me` | authenticated | Current user's profile |
| GET | `/actuator/health` | public | `{"status":"UP"}` for Docker and monitoring (no internal details) |
| POST | `/api/v1/accounts` | CUSTOMER | Open an account `{"type": "SAVINGS" \| "CURRENT"}` → `201` + `Location` |
| GET | `/api/v1/accounts` | CUSTOMER | List my accounts |
| GET | `/api/v1/accounts/{accountNumber}` | owner or ADMIN | One account (`404` if it isn't yours) |
| POST | `/api/v1/accounts/{accountNumber}/close` | owner | Close an account with zero balance |
| POST | `/api/v1/accounts/{accountNumber}/deposit` | owner or ADMIN | Deposit `{"amount": 500.00, "description": "…"}` → `201` |
| POST | `/api/v1/accounts/{accountNumber}/withdraw` | owner | Withdraw `{"amount": 100.00}` → `201` |
| POST | `/api/v1/transfers` | CUSTOMER | Transfer `{"fromAccount", "toAccount", "amount", "description"}` → `201` |
| GET | `/api/v1/transactions/{reference}` | participant or ADMIN | One transaction (`404` for anyone else) |
| GET | `/api/v1/accounts/{accountNumber}/transactions` | owner or ADMIN | History, newest first; `?from=2026-12-01&to=2026-12-31&page=0&size=20` |
| GET | `/api/v1/accounts/{accountNumber}/mini-statement` | owner or ADMIN | Balance + last 10 transactions |
| GET | `/api/v1/admin/users` | ADMIN | Paginated list of users |
| POST | `/api/v1/admin/users/{userId}/disable` · `/enable` | ADMIN | Block or restore a user `{"reason": "…"}` |
| GET | `/api/v1/admin/accounts` | ADMIN | Search accounts `?status=FROZEN&ownerId=7` |
| POST | `/api/v1/admin/accounts/{accountNumber}/freeze` · `/unfreeze` | ADMIN | Stop or resume all money movement `{"reason": "…"}` |
| GET | `/api/v1/admin/transactions` | ADMIN | All transactions `?accountNumber=&type=TRANSFER&from=&to=` |
| GET | `/api/v1/admin/audit-logs` | ADMIN | Audit trail `?actorUserId=&action=&outcome=FAILURE&targetId=&from=&to=` |

Dates (`from`, `to`) are calendar days in the bank's time zone, both inclusive. History and admin lists are always sorted newest first.

All three money-movement endpoints **require** an `Idempotency-Key` header (8–100 characters: letters, digits, `-`, `_`; a UUID is ideal). Sending the same request again with the same key returns the original transaction with `Idempotent-Replayed: true` and moves no money. Reusing a key for a *different* request is refused with `IDEMPOTENCY_KEY_REUSED`. `balanceAfter` in a response is the balance of *your* account after the transaction.

### Account rules

| Setting (`app.accounts.*`) | Default | Meaning |
|---|---|---|
| `currency` | `BDT` | Currency of new accounts |
| `max-per-customer` | `5` | Maximum open (not closed) accounts per customer |
| `daily-transfer-limit.savings` | `50000.00` | Total a savings account may send by transfer per day |
| `daily-transfer-limit.current` | `200000.00` | Same, for current accounts |
| `app.transactions.business-time-zone` | `Asia/Dhaka` | When "today" starts for the daily limit |

### Try it with PowerShell
```powershell
$body = @{ fullName = "Ayesha Rahman"; email = "ayesha@example.com"; password = "Str0ngPassw0rd" } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/auth/register -ContentType "application/json" -Body $body

$login = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/auth/login -ContentType "application/json" `
  -Body (@{ email = "ayesha@example.com"; password = "Str0ngPassw0rd" } | ConvertTo-Json)
$auth = @{ Authorization = "Bearer $($login.accessToken)" }
Invoke-RestMethod -Uri http://localhost:8080/api/v1/users/me -Headers $auth

$account = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/accounts -Headers $auth `
  -ContentType "application/json" -Body '{"type":"SAVINGS"}'
Invoke-RestMethod -Uri http://localhost:8080/api/v1/accounts -Headers $auth

# Deposit, with an idempotency key (run it twice: the second call is a replay, the balance changes once)
$key = @{ 'Idempotency-Key' = [guid]::NewGuid().ToString() }
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/accounts/$($account.accountNumber)/deposit" `
  -Headers ($auth + $key) -ContentType "application/json" -Body '{"amount":1500.00,"description":"Salary"}'
```

### Run the end-to-end smoke test
With the app running (admin checks run when `ADMIN_EMAIL`/`ADMIN_PASSWORD` are in `.env`):
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test.ps1
```

### Prove the concurrency guarantees
With the app running:
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\concurrency-check.ps1
```
It fires 40 crossing transfers (deadlock test), 60 simultaneous transfers against a balance that covers only 40 (overdraft race), and 20 identical requests with one idempotency key, then checks that exactly the right number succeed and that no money is created or lost.

### Error format
Every error (including 401 and 403 from the security layer) uses the same JSON shape:
```json
{
  "detail": "One or more fields are invalid",
  "status": 400,
  "title": "Bad Request",
  "code": "VALIDATION_ERROR",
  "timestamp": "2026-12-07T10:00:00Z",
  "errors": { "password": "Password must be 8 to 72 characters" }
}
```

| Status | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | A body field, path variable or parameter is invalid |
| 400 | `MALFORMED_REQUEST` | Body missing, invalid JSON, or wrong value type (e.g. unknown account type) |
| 400 | `MISSING_HEADER` | A required header (e.g. `Idempotency-Key`) is missing |
| 400 | `INVALID_DATE_RANGE` | `from` is after `to` |
| 401 | `UNAUTHORIZED` | No token, or the token is invalid or expired |
| 401 | `INVALID_CREDENTIALS` | Wrong email or password at login |
| 403 | `FORBIDDEN` | Valid token, but the role isn't allowed |
| 403 | `USER_DISABLED` | The user was disabled after the token was issued |
| 404 | `NOT_FOUND` / `ACCOUNT_NOT_FOUND` / `TRANSACTION_NOT_FOUND` | Doesn't exist, or isn't yours |
| 405 | `METHOD_NOT_ALLOWED` | Wrong HTTP method for this URL |
| 409 | `EMAIL_ALREADY_REGISTERED` | Email is already taken |
| 409 | `ACCOUNT_CLOSED` / `ACCOUNT_FROZEN` / `ACCOUNT_NOT_FROZEN` | Account state doesn't allow the action |
| 409 | `USER_ALREADY_DISABLED` / `USER_ALREADY_ACTIVE` | User is already in the requested state |
| 409 | `ACCOUNT_BALANCE_NOT_ZERO` | Tried to close an account that still holds money |
| 422 | `ACCOUNT_LIMIT_REACHED` | Customer already has the maximum number of open accounts |
| 422 | `INSUFFICIENT_FUNDS` | Balance too low for the withdrawal or transfer |
| 422 | `DAILY_LIMIT_EXCEEDED` | Transfer would pass today's limit; response includes `dailyLimit`, `usedToday`, `remainingToday` |
| 422 | `SAME_ACCOUNT_TRANSFER` | Source and destination are the same |
| 422 | `DESTINATION_ACCOUNT_NOT_FOUND` / `DESTINATION_ACCOUNT_UNAVAILABLE` | Recipient account doesn't exist, or can't receive money |
| 422 | `CURRENCY_MISMATCH` | Accounts use different currencies |
| 422 | `IDEMPOTENCY_KEY_REUSED` | Same `Idempotency-Key` sent with a different request |
| 422 | `CANNOT_DISABLE_SELF` | An admin tried to disable their own account |
| 429 | `TOO_MANY_LOGIN_ATTEMPTS` | Too many failed sign-ins for this email or IP; includes `retryAfterSeconds` and a `Retry-After` header |
| 500 | `INTERNAL_ERROR` | Unexpected error (details are logged, never returned) |

## Security decisions

- **Passwords** are hashed with BCrypt (cost 12) and never returned by the API.
- **Login rate limiting**: after 5 failed sign-ins for one email, or 20 from one IP, within 15 minutes, sign-in is paused with `429` and a `Retry-After` header, even for the right password, so guessing gains nothing. Only failures count, and a success clears the email's count. Counters are in memory (per instance, reset on restart); several instances would need a shared store such as Redis.
- **Login errors** are identical for an unknown email and a wrong password, and take the same time (a dummy BCrypt check runs for unknown emails), so attackers can't discover which emails are registered.
- **JWTs** are verified on every request (signature, expiry, issuer). The user id comes from the signed `sub` claim, never from request parameters.
- **Deny by default**: every endpoint needs a valid token unless explicitly public.
- **Admin access** is checked twice: a URL rule and `@PreAuthorize` on the controller.
- **Account ownership** is part of the SQL query (`WHERE account_number = ? AND user_id = ?`), not an `if` after loading. Another customer's account returns `404`, not `403`, so attackers can't confirm which account numbers exist.
- **Account numbers** are random (`SecureRandom`), not sequential, so they can't be guessed or counted, and their Luhn check digit catches typing mistakes.
- **Race conditions**: opening an account locks the owner's row (`SELECT … FOR UPDATE`), so parallel requests can't exceed the account limit. Closing locks the account row, so a deposit can't slip in between the zero-balance check and the status change.
- **Server decides account fields**: clients choose only the type. Owner, number, currency, limit and the zero opening balance are set by the server.
- **Money movement** is one `@Transactional` method per operation. Every account involved is locked with `SELECT … FOR UPDATE` **in ascending id order**, so two opposite transfers can't deadlock and two withdrawals can't both pass the balance check.
- **The database is the last line of defence**: `balance >= 0` CHECK, a deferred trigger that rejects any transaction whose debits ≠ credits, and triggers that make `transactions` and `ledger_entries` append-only.
- **Idempotency**: a unique index on `(initiated_by, idempotency_key)` plus a PostgreSQL advisory lock per key; concurrent duplicates queue up and replay the first result. A SHA-256 fingerprint of the request detects a key reused for a different request.
- **Transaction privacy**: a transfer's recipient sees their own `balanceAfter`, never the sender's; outsiders get `404`. Frozen and closed recipient accounts share one error code so their state isn't revealed.
- **Audit log**: a successful action and its audit row commit in the same transaction, so nothing moves money without a record. A rejected action rolls back, so its FAILURE row is written afterwards in its own transaction. Failed logins are kept with `@Transactional(noRollbackFor = …)`. The table is append-only, and the client IP is the socket address: spoofable `X-Forwarded-For` is ignored unless `FORWARD_HEADERS_STRATEGY=framework` is set behind a proxy (see the trade-off in [docs/deployment.md](docs/deployment.md)).
- **Freezing** locks the account row, so it waits for any transfer already in progress; every later transfer sees `FROZEN`. A disabled user's existing token can still read data until it expires, but can no longer move money or open accounts (those re-check the status in the database).
- **Fixed sort orders** on history and admin searches: clients choose page and size, not arbitrary sort fields.
- **Least privilege database user**: the app connects as `minibank_app`, not as a superuser.
- **Schema** changes only through Flyway; Hibernate runs in `validate` mode.

## Learning notes

Design explanations, exercises and interview questions for each part: [docs/learning](docs/learning/README.md).

## Roadmap

- [x] **Part 1**: Setup, Flyway, users, registration, login, JWT, roles, Swagger
- [x] **Part 2**: Savings/current accounts, ownership checks
- [x] **Part 3**: Deposit, withdraw, transfer (ACID, pessimistic locking, double-entry ledger, daily limits, idempotency)
- [x] **Part 4**: Transaction history, mini statement, admin tools, account freezing, audit log
- [x] **Part 5**: Full error catalogue, integration and concurrency tests, Docker Compose, GitHub Actions
- [x] **Web app**: React frontend for customers and admins on top of the API
