# Part 1: Foundations, identity and security

## What was built
- Spring Boot 4 project, layered packages, Flyway migration V1 (`users`)
- `POST /auth/register`, `POST /auth/login` (JWT), `GET /users/me`, `GET /admin/users`
- BCrypt passwords, JWT signed with HS256, roles CUSTOMER / ADMIN, JSON errors everywhere

## Concepts to be able to explain in an interview

### 1. Spring basics
- **Inversion of control / dependency injection**: classes declare what they need in their constructor; Spring creates and wires the objects (beans). That makes them easy to test with mocks.
- **Stereotypes**: `@RestController` (HTTP), `@Service` (business rules), repositories (database). Each layer only talks to the one below it.
- **`@ConfigurationProperties` records**: typed, validated configuration (`app.jwt.*`, `app.accounts.*`) instead of scattered `@Value` strings.

### 2. JPA and Flyway
- An `@Entity` maps a class to a table; Hibernate writes the SQL.
- **Flyway owns the schema** (versioned SQL files); Hibernate only *validates* it (`ddl-auto: validate`). Schema changes are reviewed, repeatable and never improvised by an ORM.
- `open-in-view: false`: no lazy database access from controllers; each request's data access ends in the service.

### 3. Passwords
BCrypt is slow on purpose, and the cost factor (12) makes brute force expensive. Each hash has its own salt, so equal passwords produce different hashes. The 72-byte input limit is why passwords are capped at 72 characters.

### 4. JWT
A signed token: `header.payload.signature`. The server checks the signature, expiry and issuer on every request, with no session stored. Claims used: `sub` (user id), `role`, `exp`, `iss`, `jti`. The user id **always** comes from the verified token, never from the request body or URL.
Trade-off: a JWT can't be revoked before it expires, hence a short lifetime (30 minutes).

### 5. Spring Security
- A chain of servlet filters runs before any controller.
- Stateless (no session), CSRF off (no cookies, so CSRF doesn't apply), **deny by default**.
- Role checks twice: URL rules plus `@PreAuthorize` on the method (defence in depth).
- 401 = "who are you?" (no or invalid token); 403 = "I know you, but no".

### 6. User enumeration
Login gives the same error and takes the same time whether the email exists or not (a dummy BCrypt check runs for unknown emails). Otherwise attackers could build a list of customers.

### 7. Errors
One JSON shape (RFC 7807 `ProblemDetail`) with a stable `code`. Clients switch on `code`, not on English messages. Stack traces are logged, never returned.

## Interview questions
- What's the difference between authentication and authorization?
- Why store a hash and not an encrypted password?
- Why are JWTs hard to revoke, and what can you do about it?
- What is CSRF, and why can this API disable protection against it?
