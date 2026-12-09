package com.minibank.account;

import java.time.Clock;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minibank.account.dto.AccountResponse;
import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditEvent;
import com.minibank.audit.AuditService;
import com.minibank.audit.AuditTargetType;
import com.minibank.account.dto.OpenAccountRequest;
import com.minibank.common.exception.ResourceNotFoundException;
import com.minibank.common.exception.UserNotActiveException;
import com.minibank.security.AuthenticatedUser;
import com.minibank.user.User;
import com.minibank.user.UserRepository;

/**
 * Account use cases: open, list, view and close.
 *
 * <p>Ownership rule: a customer can only ever see or change their own accounts.
 * The check is not an "if" after loading the account; it is part of the database
 * query itself ({@code ... AND user_id = ?}). Someone else's account is never even
 * loaded, so there is no code path where we could forget to check.
 */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    /** Collisions are astronomically unlikely (9 x 10^11 possible numbers), but we still check. */
    private static final int MAX_NUMBER_ATTEMPTS = 5;

    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final AccountNumberGenerator numberGenerator;
    private final AccountProperties properties;
    private final Clock clock;
    private final AuditService auditService;

    public AccountService(AccountRepository accountRepository,
                          UserRepository userRepository,
                          AccountNumberGenerator numberGenerator,
                          AccountProperties properties,
                          Clock clock,
                          AuditService auditService) {
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.numberGenerator = numberGenerator;
        this.properties = properties;
        this.clock = clock;
        this.auditService = auditService;
    }

    @Transactional
    public AccountResponse openAccount(AuthenticatedUser caller, OpenAccountRequest request) {
        // Lock the owner's row: concurrent "open account" calls by the same customer
        // queue up here, so the count below is always accurate.
        User owner = userRepository.findByIdForUpdate(caller.id())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!owner.isActive()) {
            throw new UserNotActiveException();
        }

        long openAccounts = accountRepository.countByOwnerIdAndStatusNot(owner.getId(), AccountStatus.CLOSED);
        if (openAccounts >= properties.maxPerCustomer()) {
            throw new AccountLimitReachedException(properties.maxPerCustomer());
        }

        Account account = new Account(
                newUniqueAccountNumber(),
                owner,
                request.type(),
                properties.currency(),
                properties.dailyTransferLimitFor(request.type()));
        accountRepository.save(account);

        auditService.record(AuditEvent.of(AuditAction.ACCOUNT_OPENED).actor(caller)
                .target(AuditTargetType.ACCOUNT, account.getAccountNumber())
                .detail("type", account.getType()));
        log.info("Opened {} account id={} for userId={}", account.getType(), account.getId(), owner.getId());
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> listMyAccounts(AuthenticatedUser caller) {
        return accountRepository.findByOwnerIdOrderByCreatedAtAsc(caller.id()).stream()
                .map(AccountResponse::from)
                .toList();
    }

    /** Customers see only their own accounts; admins may look at any account. */
    @Transactional(readOnly = true)
    public AccountResponse getAccount(AuthenticatedUser caller, String accountNumber) {
        return AccountResponse.from(findAccessibleAccount(caller, accountNumber));
    }

    /** Only the owner can close an account, and only when its balance is zero. */
    @Transactional
    public AccountResponse closeAccount(AuthenticatedUser caller, String accountNumber) {
        Account account = accountRepository.findOwnedForUpdate(accountNumber, caller.id())
                .orElseThrow(AccountNotFoundException::new);

        account.close(clock.instant());
        // No save() needed: the entity is "managed" inside this transaction, so Hibernate
        // notices the change and writes an UPDATE when the transaction commits.

        auditService.record(AuditEvent.of(AuditAction.ACCOUNT_CLOSED).actor(caller)
                .target(AuditTargetType.ACCOUNT, account.getAccountNumber()));
        log.info("Closed account id={} by userId={}", account.getId(), caller.id());
        return AccountResponse.from(account);
    }

    /**
     * The single place that decides "may this caller see this account?".
     * Statements and history reuse it.
     */
    @Transactional(readOnly = true)
    public Account findAccessibleAccount(AuthenticatedUser caller, String accountNumber) {
        return (caller.isAdmin()
                ? accountRepository.findByAccountNumber(accountNumber)
                : accountRepository.findByAccountNumberAndOwnerId(accountNumber, caller.id()))
                .orElseThrow(AccountNotFoundException::new);
    }

    private String newUniqueAccountNumber() {
        for (int attempt = 0; attempt < MAX_NUMBER_ATTEMPTS; attempt++) {
            String candidate = numberGenerator.next();
            if (!accountRepository.existsByAccountNumber(candidate)) {
                // The UNIQUE constraint still protects us if another transaction
                // inserts the same number between this check and our INSERT.
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique account number");
    }
}
