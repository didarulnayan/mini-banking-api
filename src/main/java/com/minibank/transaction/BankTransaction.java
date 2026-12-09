package com.minibank.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

import com.minibank.account.Account;
import com.minibank.user.User;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * A posted money movement (one row in {@code transactions}) together with its ledger entries.
 * Named BankTransaction so it is never confused with a database transaction (@Transactional).
 *
 * <p>Created only through the three factory methods, which always add balanced ledger
 * entries. Nothing can change it afterwards ({@code @Immutable} + append-only trigger).
 */
@Entity
@Immutable
@Table(name = "transactions")
public class BankTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Public, unguessable id shown to clients (the internal numeric id stays private). */
    @Column(name = "reference", nullable = false, updatable = false)
    private UUID reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private TransactionType type;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_account_id", updatable = false)
    private Account sourceAccount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_account_id", updatable = false)
    private Account destinationAccount;

    @Column(name = "description", length = 140, updatable = false)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "initiated_by", nullable = false, updatable = false)
    private User initiatedBy;

    @Column(name = "idempotency_key", length = 100, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_hash", length = 64, updatable = false)
    private String requestHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** CascadeType.PERSIST: saving the transaction also inserts its entries. */
    @OneToMany(mappedBy = "transaction", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<LedgerEntry> entries = new ArrayList<>();

    protected BankTransaction() {
    }

    private BankTransaction(TransactionType type, BigDecimal amount, String currency,
                            Account sourceAccount, Account destinationAccount, String description,
                            User initiatedBy, IdempotencyKey idempotency, Instant createdAt) {
        this.reference = UUID.randomUUID();
        this.type = Objects.requireNonNull(type);
        this.amount = Objects.requireNonNull(amount);
        this.currency = Objects.requireNonNull(currency);
        this.sourceAccount = sourceAccount;
        this.destinationAccount = destinationAccount;
        this.description = description;
        this.initiatedBy = Objects.requireNonNull(initiatedBy);
        this.idempotencyKey = idempotency == null ? null : idempotency.key();
        this.requestHash = idempotency == null ? null : idempotency.requestHash();
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    /**
     * Records a deposit. Call after {@code account.credit(amount)} so the entry captures
     * the new balance. Books: DEBIT bank cash, CREDIT customer account.
     */
    static BankTransaction deposit(Account account, BigDecimal amount, String description,
                                   User initiatedBy, IdempotencyKey idempotency, Instant now) {
        BankTransaction tx = new BankTransaction(TransactionType.DEPOSIT, amount, account.getCurrency(),
                null, account, description, initiatedBy, idempotency, now);
        tx.entries.add(LedgerEntry.bankCash(tx, EntryDirection.DEBIT, amount, now));
        tx.entries.add(LedgerEntry.customer(tx, account, EntryDirection.CREDIT, amount, now));
        return tx;
    }

    /** Records a withdrawal (after {@code account.debit}). Books: DEBIT customer, CREDIT bank cash. */
    static BankTransaction withdrawal(Account account, BigDecimal amount, String description,
                                      User initiatedBy, IdempotencyKey idempotency, Instant now) {
        BankTransaction tx = new BankTransaction(TransactionType.WITHDRAWAL, amount, account.getCurrency(),
                account, null, description, initiatedBy, idempotency, now);
        tx.entries.add(LedgerEntry.customer(tx, account, EntryDirection.DEBIT, amount, now));
        tx.entries.add(LedgerEntry.bankCash(tx, EntryDirection.CREDIT, amount, now));
        return tx;
    }

    /** Records a transfer (after debit + credit). Books: DEBIT source, CREDIT destination. */
    static BankTransaction transfer(Account source, Account destination, BigDecimal amount, String description,
                                    User initiatedBy, IdempotencyKey idempotency, Instant now) {
        BankTransaction tx = new BankTransaction(TransactionType.TRANSFER, amount, source.getCurrency(),
                source, destination, description, initiatedBy, idempotency, now);
        tx.entries.add(LedgerEntry.customer(tx, source, EntryDirection.DEBIT, amount, now));
        tx.entries.add(LedgerEntry.customer(tx, destination, EntryDirection.CREDIT, amount, now));
        return tx;
    }

    /** The account whose point of view a response is shown from: the one the caller acted on. */
    public Account primaryAccount() {
        return type == TransactionType.DEPOSIT ? destinationAccount : sourceAccount;
    }

    /** Balance of the given account right after this transaction, if it took part. */
    public Optional<BigDecimal> balanceAfterFor(Account account) {
        return entries.stream()
                .filter(e -> e.getAccount() != null && e.getAccount().getId().equals(account.getId()))
                .map(LedgerEntry::getBalanceAfter)
                .findFirst();
    }

    public boolean involves(Long accountOwnerId) {
        return (sourceAccount != null && sourceAccount.isOwnedBy(accountOwnerId))
                || (destinationAccount != null && destinationAccount.isOwnedBy(accountOwnerId));
    }

    public Long getId() {
        return id;
    }

    public UUID getReference() {
        return reference;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Account getSourceAccount() {
        return sourceAccount;
    }

    public Account getDestinationAccount() {
        return destinationAccount;
    }

    public String getDescription() {
        return description;
    }

    public User getInitiatedBy() {
        return initiatedBy;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<LedgerEntry> getEntries() {
        return Collections.unmodifiableList(entries);
    }
}
