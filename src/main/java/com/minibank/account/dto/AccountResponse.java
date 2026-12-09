package com.minibank.account.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.minibank.account.Account;
import com.minibank.account.AccountStatus;
import com.minibank.account.AccountType;

/**
 * What the API shows about an account. The internal database id, the owner's details
 * and the optimistic-lock version stay hidden; clients identify accounts by number.
 */
public record AccountResponse(
        String accountNumber,
        AccountType type,
        String currency,
        BigDecimal balance,
        BigDecimal dailyTransferLimit,
        AccountStatus status,
        Instant createdAt,
        Instant closedAt) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getAccountNumber(),
                account.getType(),
                account.getCurrency(),
                account.getBalance(),
                account.getDailyTransferLimit(),
                account.getStatus(),
                account.getCreatedAt(),
                account.getClosedAt());
    }
}
