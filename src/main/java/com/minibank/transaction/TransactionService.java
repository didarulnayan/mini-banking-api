package com.minibank.transaction;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minibank.account.Account;
import com.minibank.account.AccountNotFoundException;
import com.minibank.account.AccountRepository;
import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditEvent;
import com.minibank.audit.AuditService;
import com.minibank.audit.AuditTargetType;
import com.minibank.common.exception.UserNotActiveException;
import com.minibank.security.AuthenticatedUser;
import com.minibank.transaction.dto.AmountRequest;
import com.minibank.transaction.dto.TransactionResponse;
import com.minibank.transaction.dto.TransferRequest;
import com.minibank.user.User;
import com.minibank.user.UserRepository;

/**
 * Deposits, withdrawals and transfers.
 *
 * <p>Every public method is ONE database transaction ({@code @Transactional}): either all
 * of its changes are saved (balances, transaction row, ledger entries) or none are. If
 * anything throws halfway, for example the destination account turns out to be frozen
 * after the source was already debited in memory, Spring rolls everything back. That is
 * the "A" (atomicity) in ACID.
 *
 * <p>The same steps happen in every operation, in this order:
 * <ol>
 *   <li><b>Idempotency</b>: lock the user's Idempotency-Key. If a transaction with this key
 *       already exists, return it (a retry) or refuse (key reused for another request).</li>
 *   <li><b>Authorization</b>: the caller must be active and own the account money leaves.</li>
 *   <li><b>Locking</b>: {@code SELECT ... FOR UPDATE} on every account involved, in
 *       ascending id order. While we hold the lock, nobody else can change these balances,
 *       so "check balance, then subtract" cannot be interleaved with another request.</li>
 *   <li><b>Rules</b>: account status, currency, daily limit, sufficient funds.</li>
 *   <li><b>Posting</b>: change balances and insert the transaction with balanced ledger entries.</li>
 * </ol>
 */
@Service
public class TransactionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionService.class);

    private final BankTransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final TransactionProperties properties;
    private final Clock clock;
    private final AuditService auditService;

    public TransactionService(BankTransactionRepository transactionRepository,
                              AccountRepository accountRepository,
                              UserRepository userRepository,
                              TransactionProperties properties,
                              Clock clock,
                              AuditService auditService) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.properties = properties;
        this.clock = clock;
        this.auditService = auditService;
    }

    /**
     * Customers deposit into their own accounts; an admin (acting as a bank teller) may
     * deposit into any account.
     */
    @Transactional
    public TransactionResult deposit(AuthenticatedUser caller, String accountNumber,
                                     AmountRequest request, String idempotencyKey) {
        String description = clean(request.description());
        IdempotencyKey key = IdempotencyKey.of(idempotencyKey, TransactionType.DEPOSIT,
                null, accountNumber, request.amount(), description);
        Optional<TransactionResult> replay = replayIfDuplicate(caller, key);
        if (replay.isPresent()) {
            return replay.get();
        }

        User initiator = activeUser(caller);
        Long accountId = (caller.isAdmin()
                ? accountRepository.findIdByAccountNumber(accountNumber)
                : accountRepository.findIdByAccountNumberAndOwnerId(accountNumber, caller.id()))
                .orElseThrow(AccountNotFoundException::new);

        Account account = lockInIdOrder(accountId).get(accountId);
        account.credit(request.amount());

        BankTransaction tx = BankTransaction.deposit(account, request.amount(), description,
                initiator, key, clock.instant());
        transactionRepository.save(tx);
        audit(AuditAction.DEPOSIT, caller, tx);
        log.info("Deposit {} posted: account id={} amount={}", tx.getReference(), account.getId(), tx.getAmount());
        return new TransactionResult(TransactionResponse.from(tx, account), false);
    }

    /** Only the owner can withdraw from an account. */
    @Transactional
    public TransactionResult withdraw(AuthenticatedUser caller, String accountNumber,
                                      AmountRequest request, String idempotencyKey) {
        String description = clean(request.description());
        IdempotencyKey key = IdempotencyKey.of(idempotencyKey, TransactionType.WITHDRAWAL,
                accountNumber, null, request.amount(), description);
        Optional<TransactionResult> replay = replayIfDuplicate(caller, key);
        if (replay.isPresent()) {
            return replay.get();
        }

        User initiator = activeUser(caller);
        Long accountId = accountRepository.findIdByAccountNumberAndOwnerId(accountNumber, caller.id())
                .orElseThrow(AccountNotFoundException::new);

        Account account = lockInIdOrder(accountId).get(accountId);
        account.debit(request.amount());   // throws INSUFFICIENT_FUNDS / ACCOUNT_FROZEN / ACCOUNT_CLOSED

        BankTransaction tx = BankTransaction.withdrawal(account, request.amount(), description,
                initiator, key, clock.instant());
        transactionRepository.save(tx);
        audit(AuditAction.WITHDRAWAL, caller, tx);
        log.info("Withdrawal {} posted: account id={} amount={}", tx.getReference(), account.getId(), tx.getAmount());
        return new TransactionResult(TransactionResponse.from(tx, account), false);
    }

    /** From one of the caller's accounts to any active account at the bank. */
    @Transactional
    public TransactionResult transfer(AuthenticatedUser caller, TransferRequest request, String idempotencyKey) {
        String description = clean(request.description());
        IdempotencyKey key = IdempotencyKey.of(idempotencyKey, TransactionType.TRANSFER,
                request.fromAccount(), request.toAccount(), request.amount(), description);
        Optional<TransactionResult> replay = replayIfDuplicate(caller, key);
        if (replay.isPresent()) {
            return replay.get();
        }

        if (request.fromAccount().equals(request.toAccount())) {
            throw TransactionRuleException.sameAccount();
        }
        User initiator = activeUser(caller);
        Long sourceId = accountRepository.findIdByAccountNumberAndOwnerId(request.fromAccount(), caller.id())
                .orElseThrow(AccountNotFoundException::new);
        Long destinationId = accountRepository.findIdByAccountNumber(request.toAccount())
                .orElseThrow(TransactionRuleException::destinationNotFound);

        Map<Long, Account> locked = lockInIdOrder(sourceId, destinationId);
        Account source = locked.get(sourceId);
        Account destination = locked.get(destinationId);

        source.assertActive();
        if (!destination.isActive()) {
            throw TransactionRuleException.destinationUnavailable();
        }
        if (!source.getCurrency().equals(destination.getCurrency())) {
            throw TransactionRuleException.currencyMismatch();
        }
        enforceDailyLimit(source, request.amount());

        source.debit(request.amount());
        destination.credit(request.amount());

        BankTransaction tx = BankTransaction.transfer(source, destination, request.amount(), description,
                initiator, key, clock.instant());
        transactionRepository.save(tx);
        audit(AuditAction.TRANSFER, caller, tx);
        log.info("Transfer {} posted: from id={} to id={} amount={}",
                tx.getReference(), source.getId(), destination.getId(), tx.getAmount());
        return new TransactionResult(TransactionResponse.from(tx, source), false);
    }

    /** Visible to admins and to the owners of the accounts involved; everyone else gets 404. */
    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(AuthenticatedUser caller, UUID reference) {
        BankTransaction tx = transactionRepository.findByReference(reference)
                .orElseThrow(TransactionNotFoundException::new);
        if (caller.isAdmin()) {
            return TransactionResponse.from(tx, tx.primaryAccount());
        }
        Account viewpoint = Stream.of(tx.getSourceAccount(), tx.getDestinationAccount())
                .filter(a -> a != null && a.isOwnedBy(caller.id()))
                .findFirst()
                .orElseThrow(TransactionNotFoundException::new);
        return TransactionResponse.from(tx, viewpoint);
    }

    // ------------------------------------------------------------------ helpers

    /** Same database transaction as the money movement: both commit, or neither. */
    private void audit(AuditAction action, AuthenticatedUser caller, BankTransaction tx) {
        auditService.record(AuditEvent.of(action).actor(caller)
                .target(AuditTargetType.TRANSACTION, tx.getReference())
                .detail("amount", tx.getAmount())
                .detail("currency", tx.getCurrency())
                .detail("from", tx.getSourceAccount() == null ? null : tx.getSourceAccount().getAccountNumber())
                .detail("to", tx.getDestinationAccount() == null ? null : tx.getDestinationAccount().getAccountNumber()));
    }

    /**
     * Serialises requests that share an Idempotency-Key, then checks for an earlier result.
     * The advisory lock is held until this database transaction ends, so a concurrent
     * duplicate waits here and, once the first commits, finds and replays its result.
     */
    private Optional<TransactionResult> replayIfDuplicate(AuthenticatedUser caller, IdempotencyKey key) {
        transactionRepository.lockIdempotencyKey(caller.id() + ":" + key.key());
        return transactionRepository.findByInitiatedByIdAndIdempotencyKey(caller.id(), key.key())
                .map(existing -> {
                    if (!existing.getRequestHash().equals(key.requestHash())) {
                        throw TransactionRuleException.idempotencyKeyReused();
                    }
                    log.info("Replayed transaction {} for repeated Idempotency-Key", existing.getReference());
                    return new TransactionResult(TransactionResponse.from(existing, existing.primaryAccount()), true);
                });
    }

    /**
     * Locks accounts in ascending id order. Why the order matters: if request 1 locks A
     * then waits for B while request 2 has locked B and waits for A, both wait forever
     * (a deadlock). When everyone locks the lower id first, that cycle cannot form.
     */
    private Map<Long, Account> lockInIdOrder(Long... accountIds) {
        Map<Long, Account> locked = new LinkedHashMap<>();
        Stream.of(accountIds).distinct().sorted().forEach(id -> locked.put(id,
                accountRepository.findByIdForUpdate(id).orElseThrow(AccountNotFoundException::new)));
        return locked;
    }

    /**
     * "Today" is the current calendar day in the bank's time zone. The sum is reliable
     * because we hold the source account's lock, so no other transfer from this account
     * can commit in between.
     */
    private void enforceDailyLimit(Account source, BigDecimal amount) {
        ZoneId zone = properties.businessTimeZone();
        LocalDate today = LocalDate.now(clock.withZone(zone));
        Instant startOfDay = today.atStartOfDay(zone).toInstant();
        Instant startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant();

        BigDecimal usedToday = transactionRepository.sumTransfersFrom(source.getId(), startOfDay, startOfTomorrow);
        if (usedToday.add(amount).compareTo(source.getDailyTransferLimit()) > 0) {
            throw TransactionRuleException.dailyLimitExceeded(source.getDailyTransferLimit(), usedToday);
        }
    }

    /** The token proves who the caller is; the database says whether they may still act. */
    private User activeUser(AuthenticatedUser caller) {
        return userRepository.findById(caller.id())
                .filter(User::isActive)
                .orElseThrow(UserNotActiveException::new);
    }

    private static String clean(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.strip();
    }
}
