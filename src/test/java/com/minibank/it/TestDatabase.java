package com.minibank.it;

import java.io.IOException;

import org.testcontainers.DockerClientFactory;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * One real PostgreSQL 18 for the whole integration-test run.
 *
 * <ul>
 *   <li><b>Docker available</b> (CI, most dev machines): a throwaway {@code postgres:18-alpine}
 *       container via Testcontainers, the same image as docker-compose.yml.</li>
 *   <li><b>No Docker</b>: an embedded PostgreSQL 18 binary (zonky), so the tests still run
 *       against the real database engine, never an in-memory imitation like H2.</li>
 * </ul>
 * Force the embedded one with {@code TEST_DATABASE=embedded}.
 */
final class TestDatabase {

    record Connection(String url, String username, String password, String kind) {
    }

    private static Connection instance;

    private TestDatabase() {
    }

    static synchronized Connection get() {
        if (instance == null) {
            instance = dockerAvailable() ? startContainer() : startEmbedded();
            System.out.println("Integration tests use PostgreSQL: " + instance.kind());
        }
        return instance;
    }

    private static boolean dockerAvailable() {
        if ("embedded".equalsIgnoreCase(System.getenv("TEST_DATABASE"))) {
            return false;
        }
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable notAvailable) {
            return false;
        }
    }

    @SuppressWarnings("resource") // stopped by Testcontainers' cleanup container when the JVM exits
    private static Connection startContainer() {
        PostgreSQLContainer container = new PostgreSQLContainer("postgres:18-alpine");
        container.start();
        return new Connection(container.getJdbcUrl(), container.getUsername(), container.getPassword(),
                "Testcontainers (" + container.getDockerImageName() + ")");
    }

    private static Connection startEmbedded() {
        try {
            EmbeddedPostgres postgres = EmbeddedPostgres.builder().start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    postgres.close();
                } catch (IOException ignored) {
                    // the JVM is exiting anyway
                }
            }));
            return new Connection(postgres.getJdbcUrl("postgres", "postgres"), "postgres", "postgres",
                    "embedded (zonky)");
        } catch (IOException e) {
            throw new IllegalStateException("Could not start embedded PostgreSQL", e);
        }
    }
}
