package com.minibank.account.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.minibank.account.Account;
import com.minibank.account.AccountStatus;
import com.minibank.account.AccountType;

/** What an admin sees about an account: everything a customer sees, plus who owns it. */
public record AdminAccountResponse(
        String accountNumber,
        AccountType type,
        String currency,
        BigDecimal balance,
        BigDecimal dailyTransferLimit,
        AccountStatus status,
        Long ownerId,
        String ownerEmail,
        Instant createdAt,
        Instant closedAt) {

    public static AdminAccountResponse from(Account account) {
        return new AdminAccountResponse(
                account.getAccountNumber(),
                account.getType(),
                account.getCurrency(),
                account.getBalance(),
                account.getDailyTransferLimit(),
                account.getStatus(),
                account.getOwner().getId(),
                account.getOwner().getEmail(),
                account.getCreatedAt(),
                account.getClosedAt());
    }
}
