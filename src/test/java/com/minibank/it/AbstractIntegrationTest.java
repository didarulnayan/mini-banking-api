package com.minibank.it;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.minibank.account.AccountService;
import com.minibank.account.AccountType;
import com.minibank.account.dto.OpenAccountRequest;
import com.minibank.auth.AuthService;
import com.minibank.auth.dto.RegisterRequest;
import com.minibank.security.AuthenticatedUser;
import com.minibank.transaction.TransactionService;
import com.minibank.transaction.dto.AmountRequest;
import com.minibank.user.Role;

/**
 * Base class for integration tests: the full Spring application (every bean, Flyway,
 * Hibernate, security) against a real PostgreSQL.
 *
 * <p>All subclasses share one cached Spring context and one database, so every test
 * creates its own fresh users and accounts and never depends on rows from another test.
 */
@SpringBootTest
public abstract class AbstractIntegrationTest {

    protected static final String ADMIN_EMAIL = "admin@it.test";
    protected static final String ADMIN_PASSWORD = "It-Admin-Passw0rd";
    protected static final String CUSTOMER_PASSWORD = "Customer-Passw0rd";

    /** Test-only signing key (48 random bytes, Base64). Never used outside the test JVM. */
    private static final String TEST_JWT_SECRET = "dGVzdC1vbmx5LWp3dC1rZXktZm9yLWludGVncmF0aW9uLXRlc3RzLW5vdC1zZWNyZXQ=";

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        TestDatabase.Connection db = TestDatabase.get();
        registry.add("spring.datasource.url", db::url);
        registry.add("spring.datasource.username", db::username);
        registry.add("spring.datasource.password", db::password);
        registry.add("app.jwt.secret", () -> TEST_JWT_SECRET);
        registry.add("app.admin.email", () -> ADMIN_EMAIL);
        registry.add("app.admin.password", () -> ADMIN_PASSWORD);
        // Every test request comes from 127.0.0.1; a high per-IP limit keeps tests independent.
        registry.add("app.login-rate-limit.max-failures-per-ip", () -> 1000);
    }

    @Autowired protected AuthService authService;
    @Autowired protected AccountService accountService;
    @Autowired protected TransactionService transactionService;
    @Autowired protected JdbcTemplate jdbc;

    /** A registered customer with one open account. */
    protected record Customer(AuthenticatedUser user, String email, String account) {
    }

    protected Customer newCustomer(AccountType type, String openingDeposit) {
        String email = "it-" + UUID.randomUUID().toString().substring(0, 12) + "@example.test";
        Long id = authService.register(new RegisterRequest("IT Customer", email, CUSTOMER_PASSWORD)).id();
        AuthenticatedUser user = new AuthenticatedUser(id, Role.CUSTOMER);
        String account = accountService.openAccount(user, new OpenAccountRequest(type)).accountNumber();
        if (openingDeposit != null) {
            transactionService.deposit(user, account, new AmountRequest(new BigDecimal(openingDeposit), "Opening"), key());
        }
        return new Customer(user, email, account);
    }

    protected BigDecimal balanceOf(String accountNumber) {
        return jdbc.queryForObject("select balance from accounts where account_number = ?", BigDecimal.class, accountNumber);
    }

    protected static String key() {
        return UUID.randomUUID().toString();
    }
}
