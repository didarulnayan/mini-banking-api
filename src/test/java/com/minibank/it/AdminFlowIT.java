package com.minibank.it;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.minibank.account.AccountType;

/** The admin's day: find an account, freeze it, see rejected activity in the audit log, unfreeze. */
@AutoConfigureMockMvc
class AdminFlowIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    private String admin;

    @BeforeEach
    void loginAsAdmin() throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ADMIN_EMAIL + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andReturn().getResponse().getContentAsString();
        admin = "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    private String reason(String text) {
        return "{\"reason\":\"" + text + "\"}";
    }

    @Test
    void freezeBlocksMoneyMovementAndEverythingIsAudited() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, "300.00");
        Customer bob = newCustomer(AccountType.CURRENT, null);
        String accountPath = "/api/v1/admin/accounts/" + bob.account();

        mvc.perform(post(accountPath + "/freeze").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Fraud report")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"))
                .andExpect(jsonPath("$.ownerEmail").value(bob.email()));

        mvc.perform(get("/api/v1/admin/accounts").param("status", "FROZEN").param("ownerId", bob.user().id().toString())
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.totalElements").value(1));

        // A rejected transfer into the frozen account, then the audit trail shows it
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + alice.email() + "\",\"password\":\"" + CUSTOMER_PASSWORD + "\"}"))
                .andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transactionService.transfer(alice.user(),
                        new com.minibank.transaction.dto.TransferRequest(alice.account(), bob.account(),
                                new java.math.BigDecimal("10.00"), null), key()))
                .extracting("code").isEqualTo("DESTINATION_ACCOUNT_UNAVAILABLE");

        mvc.perform(get("/api/v1/admin/audit-logs").param("targetId", bob.account()).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].action", hasItem("ACCOUNT_FROZEN")))
                .andExpect(jsonPath("$.content[0].details.reason").value("Fraud report"));

        mvc.perform(post(accountPath + "/unfreeze").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Cleared")))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(post(accountPath + "/unfreeze").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Again")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FROZEN"));

        mvc.perform(get("/api/v1/admin/audit-logs").param("action", "ACCOUNT_UNFROZEN").param("outcome", "FAILURE")
                        .header("Authorization", admin))
                .andExpect(jsonPath("$.content[0].targetId").value(bob.account()))
                .andExpect(jsonPath("$.content[0].details.errorCode").value("ACCOUNT_NOT_FROZEN"));
    }

    @Test
    void adminSeesAllTransactionsAndAnyStatement() throws Exception {
        Customer alice = newCustomer(AccountType.SAVINGS, "100.00");

        mvc.perform(get("/api/v1/admin/transactions").param("accountNumber", alice.account()).param("type", "DEPOSIT")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].initiatedByUserId").value(alice.user().id()));

        mvc.perform(get("/api/v1/accounts/" + alice.account() + "/transactions").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].direction").value("CREDIT"))
                .andExpect(jsonPath("$.content[0].balanceAfter").value(100.00));

        mvc.perform(get("/api/v1/admin/transactions").param("from", "2026-12-09").param("to", "2026-12-01")
                        .header("Authorization", admin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATE_RANGE"));
    }

    @Test
    void disabledUserIsLockedOutImmediately() throws Exception {
        Customer bob = newCustomer(AccountType.SAVINGS, "20.00");
        String userPath = "/api/v1/admin/users/" + bob.user().id();

        mvc.perform(post(userPath + "/disable").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Account takeover suspected")))
                .andExpect(jsonPath("$.status").value("DISABLED"));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + bob.email() + "\",\"password\":\"" + CUSTOMER_PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        mvc.perform(post(userPath + "/enable").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(reason("Verified by phone")))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/api/v1/admin/users").header("Authorization", admin))
                .andExpect(status().isOk());
    }
}
