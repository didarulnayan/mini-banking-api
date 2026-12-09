package com.minibank.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.minibank.account.Account;
import com.minibank.transaction.BankTransaction;
import com.minibank.transaction.EntryDirection;
import com.minibank.transaction.LedgerEntry;
import com.minibank.transaction.TransactionType;

/**
 * One line of a bank statement, from the account holder's point of view.
 * {@code direction}: CREDIT = money in, DEBIT = money out.
 * {@code counterpartyAccount}: the other account of a transfer (null for cash deposits/withdrawals).
 */
public record StatementLine(
        UUID reference,
        TransactionType type,
        EntryDirection direction,
        BigDecimal amount,
        BigDecimal balanceAfter,
        String counterpartyAccount,
        String description,
        Instant createdAt) {

    public static StatementLine from(LedgerEntry entry) {
        BankTransaction tx = entry.getTransaction();
        Account counterparty = entry.getDirection() == EntryDirection.DEBIT
                ? tx.getDestinationAccount()
                : tx.getSourceAccount();
        return new StatementLine(
                tx.getReference(),
                tx.getType(),
                entry.getDirection(),
                entry.getAmount(),
                entry.getBalanceAfter(),
                counterparty == null ? null : counterparty.getAccountNumber(),
                tx.getDescription(),
                entry.getCreatedAt());
    }
}
