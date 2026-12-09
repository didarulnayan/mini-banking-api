# Mini Banking REST API

A banking backend built with **Java 25** and **Spring Boot 4**: JWT authentication, customer and admin roles, and (in later parts) savings/current accounts, ACID money transfers with pessimistic locking, a double-entry ledger and audit logs.

> **Status:** Parts 1 and 2 of 5 done (identity, security, accounts). See the [roadmap](#roadmap).

## Features (so far)

- Customer registration with validation and **BCrypt** password hashing
- Login that returns a signed **JWT** (HS256, 30-minute expiry)
- **Role-based access**: `CUSTOMER` and `ADMIN`; `/api/v1/admin/**` is admin-only
- First admin created from environment variables (no hard-coded credentials)
- **Savings and current accounts** with 13-digit random account numbers protected by a **Luhn check digit**
- **Ownership verification** built into every account query; another customer's account is indistinguishable from a non-existent one
- Bank policy in configuration: currency, daily transfer limit per account type, max open accounts per customer (enforced safely under concurrency)
- Close an account only when its balance is zero and it isn't frozen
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
| Tests | JUnit 5, Mockito, AssertJ |
| Build | Maven (wrapper included) |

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
```

## Project structure

```
src/main/java/com/minibank
├── MiniBankingApiApplication.java   entry point
├── account/      Account entity, repository, service, controller, number generator, DTOs
├── admin/        admin-only endpoints
├── auth/         register + login (controller, service, DTOs)
├── common/       shared DTOs (PageResponse) and exception handling
├── config/       Clock and OpenAPI configuration
├── security/     SecurityConfig, JWT encoder/decoder, TokenService, CurrentUser
└── user/         User entity, repository, service, /users/me, admin bootstrap
src/main/resources
├── application.yml
└── db/migration/ V1__create_users_table.sql, V2__create_accounts_table.sql
```

## Getting started (Windows)

### Prerequisites
- JDK 25 (`java -version`)
- PostgreSQL 18 with Command Line Tools (`psql --version`)
- Git

### 1. Configure secrets
```powershell
Copy-Item .env.example .env
```
Edit `.env` and replace every placeholder. Generate random values with:
```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```
`.env` is git-ignored. Never commit it.

### 2. Create the database and app user
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\setup-dev-database.ps1
```
It asks for your PostgreSQL superuser (`postgres`) password once, then creates a non-superuser role and a database owned by it.

### 3. Run
```powershell
.\mvnw.cmd spring-boot:run
```
Flyway creates the tables on first start. Open **http://localhost:8080/swagger-ui.html**.

### 4. Run tests
```powershell
.\mvnw.cmd test
```

## Environment variables

| Variable | Required | Purpose |
|---|---|---|
| `DB_URL` | no (defaults to `jdbc:postgresql://localhost:5432/minibank`) | JDBC URL |
| `DB_USERNAME` | no (defaults to `minibank_app`) | Database user |
| `DB_PASSWORD` | **yes** | Database password |
| `JWT_SECRET` | **yes** | Base64 key, ≥ 32 bytes decoded |
| `JWT_EXPIRATION` | no (defaults to `30m`) | Token lifetime |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | no | Creates the first admin on startup |

## API (v1)

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/v1/auth/register` | public | Register a customer → `201` |
| POST | `/api/v1/auth/login` | public | Get a JWT |
| GET | `/api/v1/users/me` | authenticated | Current user's profile |
| POST | `/api/v1/accounts` | CUSTOMER | Open an account `{"type": "SAVINGS" \| "CURRENT"}` → `201` + `Location` |
| GET | `/api/v1/accounts` | CUSTOMER | List my accounts |
| GET | `/api/v1/accounts/{accountNumber}` | owner or ADMIN | One account (`404` if it isn't yours) |
| POST | `/api/v1/accounts/{accountNumber}/close` | owner | Close an account with zero balance |
| GET | `/api/v1/admin/users` | ADMIN | Paginated list of users |

### Account rules

| Setting (`app.accounts.*`) | Default | Meaning |
|---|---|---|
| `currency` | `BDT` | Currency of new accounts |
| `max-per-customer` | `5` | Maximum open (not closed) accounts per customer |
| `daily-transfer-limit.savings` | `50000.00` | Per-account daily transfer limit (enforced in Part 3) |
| `daily-transfer-limit.current` | `200000.00` | Same, for current accounts |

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
```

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
| 401 | `UNAUTHORIZED` | No token, or the token is invalid or expired |
| 401 | `INVALID_CREDENTIALS` | Wrong email or password at login |
| 403 | `FORBIDDEN` | Valid token, but the role isn't allowed |
| 403 | `USER_DISABLED` | The user was disabled after the token was issued |
| 404 | `NOT_FOUND` / `ACCOUNT_NOT_FOUND` | Doesn't exist, or isn't yours |
| 405 | `METHOD_NOT_ALLOWED` | Wrong HTTP method for this URL |
| 409 | `EMAIL_ALREADY_REGISTERED` | Email is already taken |
| 409 | `ACCOUNT_CLOSED` / `ACCOUNT_FROZEN` | Account state doesn't allow the action |
| 409 | `ACCOUNT_BALANCE_NOT_ZERO` | Tried to close an account that still holds money |
| 422 | `ACCOUNT_LIMIT_REACHED` | Customer already has the maximum number of open accounts |
| 500 | `INTERNAL_ERROR` | Unexpected error (details are logged, never returned) |

## Security decisions

- **Passwords** are hashed with BCrypt (cost 12) and never returned by the API.
- **Login errors** are identical for an unknown email and a wrong password, and take the same time (a dummy BCrypt check runs for unknown emails), so attackers can't discover which emails are registered.
- **JWTs** are verified on every request (signature, expiry, issuer). The user id comes from the signed `sub` claim, never from request parameters.
- **Deny by default**: every endpoint needs a valid token unless explicitly public.
- **Admin access** is checked twice: a URL rule and `@PreAuthorize` on the controller.
- **Account ownership** is part of the SQL query (`WHERE account_number = ? AND user_id = ?`), not an `if` after loading. Another customer's account returns `404`, not `403`, so attackers can't confirm which account numbers exist.
- **Account numbers** are random (`SecureRandom`), not sequential, so they can't be guessed or counted, and their Luhn check digit catches typing mistakes.
- **Race conditions**: opening an account locks the owner's row (`SELECT … FOR UPDATE`), so parallel requests can't exceed the account limit. Closing locks the account row, so a deposit can't slip in between the zero-balance check and the status change.
- **Server decides account fields**: clients choose only the type. Owner, number, currency, limit and the zero opening balance are set by the server.
- **Least privilege database user**: the app connects as `minibank_app`, not as a superuser.
- **Schema** changes only through Flyway; Hibernate runs in `validate` mode.

## Roadmap

- [x] **Part 1**: Setup, Flyway, users, registration, login, JWT, roles, Swagger
- [x] **Part 2**: Savings/current accounts, ownership checks
- [ ] **Part 3**: Deposit, withdraw, transfer (ACID, pessimistic locking, double-entry ledger, daily limits, idempotency)
- [ ] **Part 4**: Transaction history, mini statement, admin tools, account freezing, audit log
- [ ] **Part 5**: Full error catalogue, integration and concurrency tests, Docker Compose, GitHub Actions
