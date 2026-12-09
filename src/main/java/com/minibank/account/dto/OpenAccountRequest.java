package com.minibank.account.dto;

import com.minibank.account.AccountType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Body of POST /api/v1/accounts. The client chooses only the type. Everything else
 * (number, owner, currency, limit, zero balance) is decided by the server, so a client
 * cannot open an account for someone else or with a starting balance.
 */
public record OpenAccountRequest(
        @Schema(example = "SAVINGS")
        @NotNull(message = "Account type is required (SAVINGS or CURRENT)")
        AccountType type) {
}
