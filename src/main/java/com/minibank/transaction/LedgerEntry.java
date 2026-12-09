package com.minibank.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

import org.hibernate.annotations.Immutable;

import com.minibank.account.Account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One line in the double-entry ledger. {@code @Immutable} tells Hibernate never to issue
 * an UPDATE for this entity; the database also rejects updates (append-only trigger).
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false, updatable = false)
    private BankTransaction transaction;

    @Enumerated(EnumType.STRING)
    @Column(name = "ledger_account", nullable = false, length = 20, updatable = false)
    private LedgerAccount ledgerAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", updatable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 6, updatable = false)
    private EntryDirection direction;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "balance_after", precision = 19, scale = 2, updatable = false)
    private BigDecimal balanceAfter;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerEntry() {
    }

    private LedgerEntry(BankTransaction transaction, LedgerAccount ledgerAccount, Account account,
                        EntryDirection direction, BigDecimal amount, BigDecimal balanceAfter, Instant createdAt) {
        this.transaction = Objects.requireNonNull(transaction);
        this.ledgerAccount = Objects.requireNonNull(ledgerAccount);
        this.account = account;
        this.direction = Objects.requireNonNull(direction);
        this.amount = Objects.requireNonNull(amount);
        this.balanceAfter = balanceAfter;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    /** An entry on a customer account; records the account's balance right after posting. */
    static LedgerEntry customer(BankTransaction transaction, Account account, EntryDirection direction,
                                BigDecimal amount, Instant createdAt) {
        return new LedgerEntry(transaction, LedgerAccount.CUSTOMER, Objects.requireNonNull(account),
                direction, amount, account.getBalance(), createdAt);
    }

    /** The bank's cash side of a deposit or withdrawal. */
    static LedgerEntry bankCash(BankTransaction transaction, EntryDirection direction,
                                BigDecimal amount, Instant createdAt) {
        return new LedgerEntry(transaction, LedgerAccount.BANK_CASH, null, direction, amount, null, createdAt);
    }

    public Long getId() {
        return id;
    }

    public BankTransaction getTransaction() {
        return transaction;
    }

    public LedgerAccount getLedgerAccount() {
        return ledgerAccount;
    }

    public Account getAccount() {
        return account;
    }

    public EntryDirection getDirection() {
        return direction;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getBalanceAfter() {
        return balanceAfter;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
