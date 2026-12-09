package com.minibank.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.minibank.account.AccountStatus;
import com.minibank.account.AccountType;

/** Current balance plus the last few transactions, like an ATM mini statement. */
public record MiniStatementResponse(
        String accountNumber,
        AccountType type,
        AccountStatus status,
        String currency,
        BigDecimal currentBalance,
        Instant generatedAt,
        List<StatementLine> lastTransactions) {
}
