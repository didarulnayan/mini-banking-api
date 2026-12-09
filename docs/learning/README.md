# Learning notes

One file per part of the project. Each has the concepts behind the code, exercises to do yourself, and interview questions.

| Part | Notes | Main topics |
|---|---|---|
| 1 | [Foundations and security](part-1-foundations-security.md) | Spring DI, JPA + Flyway, BCrypt, JWT, Spring Security, error format |
| 2 | [Accounts](part-2-accounts.md) | BigDecimal, DB constraints, IDOR, race conditions, rich domain model |
| 3 | [Money movement](part-3-money-movement.md) | ACID, pessimistic locking, deadlocks, double-entry ledger, idempotency |
| 4 | [History, admin, audit](part-4-history-admin-audit.md) | N+1 queries, Specifications, time zones, audit logs and transactions |
| 5 | [Tests, Docker, CI](part-5-quality-docker-ci.md) | Test pyramid, Testcontainers, concurrency tests, Docker images, GitHub Actions |

## CV bullet

> Built a banking REST API in Java 25 / Spring Boot 4 with JWT auth and role-based access, ACID transfers using pessimistic row locking (deadlock-free lock ordering), a double-entry ledger enforced by PostgreSQL triggers, idempotent payment requests, daily limits, an append-only audit log, and 85 automated tests (about 91% line coverage), including concurrency tests on real PostgreSQL via Testcontainers. Dockerised, with a GitHub Actions CI pipeline.

## Suggested way to study it
1. Read a part's notes.
2. Open the files it mentions and follow one request through controller → service → repository → SQL.
3. Do the exercises without looking at the existing code first.
4. Answer the interview questions out loud.
