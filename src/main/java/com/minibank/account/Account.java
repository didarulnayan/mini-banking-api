package com.minibank.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

import com.minibank.user.User;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A bank account (one row in {@code accounts}).
 *
 * <p>The rules about an account's own state live here, in the entity, rather than in
 * the service. For example, {@link #close(Instant)} itself refuses to close an account
 * that still holds money, so no caller can forget that check.
 *
 * <p>There is deliberately no {@code setBalance}. The balance only changes through
 * {@link #debit} and {@link #credit}, which TransactionService calls while holding a
 * database lock on the row and while writing the matching ledger entries.
 */
@Entity
@Table(name = "accounts")
public class Account {

    /** Money always has exactly 2 decimal places, matching NUMERIC(19,2). */
    public static final int MONEY_SCALE = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_number", nullable = false, length = 13, updatable = false)
    private String accountNumber;

    /**
     * Many accounts belong to one user. LAZY means Hibernate does not load the User row
     * until we actually use it, which avoids an extra query when listing accounts.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User owner;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20, updatable = false)
    private AccountType type;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(name = "daily_transfer_limit", nullable = false, precision = 19, scale = 2)
    private BigDecimal dailyTransferLimit;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AccountStatus status;

    /**
     * Optimistic locking. Hibernate adds "WHERE version = ?" to every UPDATE and increments
     * the value. If someone else changed the row since we read it, the update fails instead
     * of silently overwriting their change. Part 3 adds pessimistic locks on top of this.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected Account() {
    }

    public Account(String accountNumber, User owner, AccountType type,
                   String currency, BigDecimal dailyTransferLimit) {
        this.accountNumber = Objects.requireNonNull(accountNumber);
        this.owner = Objects.requireNonNull(owner);
        this.type = Objects.requireNonNull(type);
        this.currency = Objects.requireNonNull(currency);
        this.dailyTransferLimit = Objects.requireNonNull(dailyTransferLimit).setScale(MONEY_SCALE);
        this.balance = BigDecimal.ZERO.setScale(MONEY_SCALE);
        this.status = AccountStatus.ACTIVE;
    }

    /**
     * Closes the account for good. Rules:
     * <ul>
     *   <li>already closed: refuse (nothing to do);</li>
     *   <li>frozen: refuse, because the bank is holding the account;</li>
     *   <li>money still in it: refuse, the customer must withdraw or transfer it first.</li>
     * </ul>
     */
    public void close(Instant now) {
        if (status == AccountStatus.CLOSED) {
            throw AccountStateException.closed();
        }
        if (status == AccountStatus.FROZEN) {
            throw AccountStateException.frozen();
        }
        // signum() is -1, 0 or 1. Never use equals() on BigDecimal: 0.00 is not equal to 0.
        if (balance.signum() != 0) {
            throw AccountStateException.balanceNotZero();
        }
        this.status = AccountStatus.CLOSED;
        this.closedAt = Objects.requireNonNull(now);
    }

    /**
     * Freezing stops all money movement in and out (suspected fraud, court order...).
     * The owner can still see the account. Only an ACTIVE account can be frozen.
     */
    public void freeze() {
        switch (status) {
            case ACTIVE -> status = AccountStatus.FROZEN;
            case FROZEN -> throw AccountStateException.frozen();
            case CLOSED -> throw AccountStateException.closed();
        }
    }

    public void unfreeze() {
        switch (status) {
            case FROZEN -> status = AccountStatus.ACTIVE;
            case ACTIVE -> throw AccountStateException.notFrozen();
            case CLOSED -> throw AccountStateException.closed();
        }
    }

    /**
     * Takes money out. The caller must hold a database lock on this row
     * (see TransactionService), otherwise two withdrawals could both pass the balance check.
     */
    public void debit(BigDecimal amount) {
        requirePositive(amount);
        assertActive();
        if (balance.compareTo(amount) < 0) {
            throw new InsufficientFundsException();
        }
        balance = balance.subtract(amount);
    }

    /** Puts money in. The caller must hold a database lock on this row. */
    public void credit(BigDecimal amount) {
        requirePositive(amount);
        assertActive();
        balance = balance.add(amount);
    }

    /** Money can only move in or out of an ACTIVE account. */
    public void assertActive() {
        switch (status) {
            case ACTIVE -> { }
            case FROZEN -> throw AccountStateException.frozen();
            case CLOSED -> throw AccountStateException.closed();
        }
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    private static void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > MONEY_SCALE) {
            throw new IllegalArgumentException("Amount must be positive with at most 2 decimals");
        }
    }

    public boolean isOwnedBy(Long userId) {
        return owner.getId().equals(userId);
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public User getOwner() {
        return owner;
    }

    public AccountType getType() {
        return type;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public BigDecimal getDailyTransferLimit() {
        return dailyTransferLimit;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
