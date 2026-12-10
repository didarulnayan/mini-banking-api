# Part 5: Proving it works (tests, Docker, CI)

## What was built
- 19 integration tests (`src/test/java/com/minibank/it`) against a real PostgreSQL 18
- JaCoCo coverage report with an 80% line gate (currently about 91%)
- Multi-stage `Dockerfile` (non-root, layered), `docker-compose.yml`, `.dockerignore`
- GitHub Actions: build + tests + coverage, then a Docker Compose end-to-end run
- `/actuator/health` for containers and monitoring

## Concepts to be able to explain in an interview

### 1. The test pyramid in this project
- **Unit tests** (`*Test`, Surefire, `mvnw test`): one class, collaborators mocked with Mockito. Milliseconds each. They check *rules*.
- **Integration tests** (`*IT`, Failsafe, `mvnw verify`): the whole Spring app with a real database. Seconds. They check that the *pieces fit*: SQL, locks, triggers, security filters, JSON.
- **End-to-end scripts** against a running app or container: the deployed artifact behaves.

Locking, transactions and constraints can only be proven against the real database. A mock of `findByIdForUpdate` doesn't lock anything, so the concurrency tests must be integration tests.

### 2. Why not H2?
H2 differs from PostgreSQL in locking, SQL dialect, `NUMERIC` behaviour, and it has no PL/pgSQL triggers. The ledger trigger and append-only rules would simply not exist in H2. Test with what you run in production.

### 3. Testcontainers, with a fallback
Testcontainers starts a throwaway `postgres:18-alpine` container per test run. Without Docker, `TestDatabase` falls back to an embedded PostgreSQL binary. It's the same engine, just not containerised. One database and one Spring context are shared by all ITs (Spring caches the context), so every test creates its own users and accounts.

### 4. Testing concurrency
`TransferConcurrencyIT` uses a `CountDownLatch` as a start gate, so all threads hit the service at the same moment. It then asserts *exact* outcomes: 50 × 30 from 1000 means exactly 33 successes, and the balance ends at exactly 10. Remove `@Lock(PESSIMISTIC_WRITE)` and this test fails. That's how you know it tests something real.

### 5. Testing atomicity
`TransactionIntegrityIT` uses `@MockitoSpyBean` to make the audit write (the last step of a transfer) throw. If `@Transactional` works, neither balance changed and no transaction row exists.

### 6. Docker image design
- **Multi-stage**: the JDK, Maven and source code stay in the build stage; the runtime image has only a JRE and the app.
- **Layers**: dependencies (large, rarely change) are a separate layer from application classes (small, change often), so rebuilds and pushes are fast.
- **Non-root user**: a compromised app can't modify the container's system files.
- **`.dockerignore` excludes `.env`**, so secrets never end up inside an image.
- `-XX:MaxRAMPercentage=75`: the JVM respects the container memory limit.

### 7. CI
Every pull request runs the full suite on a clean Linux machine, which catches "works on my machine" problems (line endings, file permissions: `mvnw` must be executable). Secrets for the Compose run are generated per run and masked in logs. Nothing real is stored in the repository.

## Exercises
1. Comment out `.sorted()` in `TransactionService.lockInIdOrder` and run `TransferConcurrencyIT`. Which test fails, and with which PostgreSQL error?
2. Add a `HEALTHCHECK` for the app container in docker-compose.yml.
3. Add a CI step that fails if `docker image ls` shows the image is larger than 400 MB.
4. Raise the coverage gate to 85% branch coverage and write the missing tests.

## Interview questions
- What is the difference between Surefire and Failsafe?
- Why are integration tests slower, and how do you keep them fast? (Shared container and context, unique test data instead of cleanup.)
- How do you test that something is thread-safe?
- What does a multi-stage Docker build give you?
- How do you keep secrets out of Git, images and CI logs?
