package com.minibank.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.minibank.transaction.BankTransaction;
import com.minibank.transaction.TransactionType;

/** A transaction as the bank sees it: both sides and who initiated it. */
public record AdminTransactionResponse(
        UUID reference,
        TransactionType type,
        BigDecimal amount,
        String currency,
        String fromAccount,
        String toAccount,
        String description,
        Long initiatedByUserId,
        Instant createdAt) {

    public static AdminTransactionResponse from(BankTransaction tx) {
        return new AdminTransactionResponse(
                tx.getReference(),
                tx.getType(),
                tx.getAmount(),
                tx.getCurrency(),
                tx.getSourceAccount() == null ? null : tx.getSourceAccount().getAccountNumber(),
                tx.getDestinationAccount() == null ? null : tx.getDestinationAccount().getAccountNumber(),
                tx.getDescription(),
                tx.getInitiatedBy().getId(),   // reading the id of a lazy proxy needs no query
                tx.getCreatedAt());
    }
}
