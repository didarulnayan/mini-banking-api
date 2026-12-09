package com.minibank.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.minibank.account.Account;
import com.minibank.transaction.BankTransaction;
import com.minibank.transaction.TransactionType;

/**
 * A transaction as one participant sees it. {@code balanceAfter} is the balance of the
 * viewer's own account after the transaction. A transfer recipient sees their own new
 * balance, never the sender's.
 */
public record TransactionResponse(
        UUID reference,
        TransactionType type,
        BigDecimal amount,
        String currency,
        String fromAccount,
        String toAccount,
        String description,
        BigDecimal balanceAfter,
        Instant createdAt) {

    public static TransactionResponse from(BankTransaction tx, Account viewpoint) {
        return new TransactionResponse(
                tx.getReference(),
                tx.getType(),
                tx.getAmount(),
                tx.getCurrency(),
                tx.getSourceAccount() == null ? null : tx.getSourceAccount().getAccountNumber(),
                tx.getDestinationAccount() == null ? null : tx.getDestinationAccount().getAccountNumber(),
                tx.getDescription(),
                viewpoint == null ? null : tx.balanceAfterFor(viewpoint).orElse(null),
                tx.getCreatedAt());
    }
}
