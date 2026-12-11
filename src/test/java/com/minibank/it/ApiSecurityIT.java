package com.minibank.it;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.minibank.account.AccountType;

/**
 * The HTTP layer end to end: security filters, JWT validation, role checks, ownership,
 * validation and the JSON error format. MockMvc sends requests through the real filter
 * chain and controllers without opening a network port.
 */
@AutoConfigureMockMvc
class ApiSecurityIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(json(post("/api/v1/auth/login"),
                        "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    @Test
    void registerValidatesInputAndExplainsEachField() throws Exception {
        mvc.perform(json(post("/api/v1/auth/register"), "{\"fullName\":\"\",\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void protectedEndpointsNeedAValidToken() throws Exception {
        mvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", startsWith("Bearer")))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        Customer alice = newCustomer(AccountType.SAVINGS, null);
        String token = login(alice.email(), CUSTOMER_PASSWORD);
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        mvc.perform(get("/api/v1/accounts").header("Authorization", tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customersCannotUseAdminEndpointsButAdminsCan() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, null);
        String customer = login(alice.email(), CUSTOMER_PASSWORD);
        String admin = login(ADMIN_EMAIL, ADMIN_PASSWORD);

        mvc.perform(get("/api/v1/admin/transactions").header("Authorization", customer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/v1/admin/audit-logs").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void anotherCustomersAccountIsIndistinguishableFromAMissingOne() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, "50.00");
        Customer mallory = newCustomer(AccountType.SAVINGS, null);
        String malloryToken = login(mallory.email(), CUSTOMER_PASSWORD);

        for (String path : new String[] {"", "/transactions", "/mini-statement"}) {
            mvc.perform(get("/api/v1/accounts/" + alice.account() + path).header("Authorization", malloryToken))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        }
        mvc.perform(json(post("/api/v1/transfers"), "{\"fromAccount\":\"" + alice.account() + "\",\"toAccount\":\""
                        + mallory.account() + "\",\"amount\":50.00}")
                        .header("Authorization", malloryToken).header("Idempotency-Key", key()))
                .andExpect(status().isNotFound());
    }

    @Test
    void depositNeedsAnIdempotencyKeyAndReplaysSafely() throws Exception {
        Customer alice = newCustomer(AccountType.CURRENT, null);
        String token = login(alice.email(), CUSTOMER_PASSWORD);
        String path = "/api/v1/accounts/" + alice.account() + "/deposit";

        mvc.perform(json(post(path), "{\"amount\":100.00}").header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_HEADER"));

        String idempotencyKey = key();
        String first = mvc.perform(json(post(path), "{\"amount\":100.00}")
                        .header("Authorization", token).header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(header().string("Location", startsWith("http://localhost/api/v1/transactions/")))
                .andReturn().getResponse().getContentAsString();

        mvc.perform(json(post(path), "{\"amount\":100.00}")
                        .header("Authorization", token).header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.reference").value((String) JsonPath.read(first, "$.reference")));

        mvc.perform(get("/api/v1/accounts/" + alice.account() + "/mini-statement").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBalance").value(100.00))
                .andExpect(jsonPath("$.lastTransactions.length()").value(1));
    }

    @Test
    void moneyAmountsMustHaveAtMostTwoDecimals() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, null);
        String token = login(alice.email(), CUSTOMER_PASSWORD);

        mvc.perform(json(post("/api/v1/accounts/" + alice.account() + "/deposit"), "{\"amount\":10.005}")
                        .header("Authorization", token).header("Idempotency-Key", key()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void healthAndApiDocsArePublicAndRevealNothingInternal() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$", not(hasKey("components"))));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedWrongPasswordsPauseSignInForThatEmail() throws Exception {
        Customer victim = newCustomer(AccountType.SAVINGS, null);
        String wrong = "{\"email\":\"" + victim.email() + "\",\"password\":\"Wrong-Passw0rd\"}";
        for (int i = 0; i < 5; i++) { // default limit: 5 failures per email
            mvc.perform(json(post("/api/v1/auth/login"), wrong)).andExpect(status().isUnauthorized());
        }

        // Even the right password is refused while paused, so guessing gains nothing.
        mvc.perform(json(post("/api/v1/auth/login"),
                        "{\"email\":\"" + victim.email() + "\",\"password\":\"" + CUSTOMER_PASSWORD + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_LOGIN_ATTEMPTS"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(greaterThan(0)));
    }
}
