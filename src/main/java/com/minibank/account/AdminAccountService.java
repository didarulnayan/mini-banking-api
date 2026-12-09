package com.minibank.account;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minibank.account.dto.AdminAccountResponse;
import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditEvent;
import com.minibank.audit.AuditService;
import com.minibank.audit.AuditTargetType;
import com.minibank.common.dto.PageResponse;
import com.minibank.security.AuthenticatedUser;

import jakarta.persistence.criteria.Predicate;

/** Admin operations on accounts: search, freeze, unfreeze. Callers are checked to be ADMIN. */
@Service
public class AdminAccountService {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountService.class);

    private final AccountRepository accountRepository;
    private final AuditService auditService;

    public AdminAccountService(AccountRepository accountRepository, AuditService auditService) {
        this.accountRepository = accountRepository;
        this.auditService = auditService;
    }

    /**
     * Search with optional filters. A JPA {@link Specification} builds the WHERE clause
     * from only the filters that were supplied, without string-concatenated SQL.
     * Sorting is fixed (newest first) so clients can't sort by arbitrary internal fields.
     */
    @Transactional(readOnly = true)
    public PageResponse<AdminAccountResponse> search(AccountStatus status, Long ownerId, Pageable pageable) {
        Specification<Account> spec = (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (status != null) {
                where.add(cb.equal(root.get("status"), status));
            }
            if (ownerId != null) {
                where.add(cb.equal(root.get("owner").get("id"), ownerId));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return PageResponse.from(accountRepository.findAll(spec, page), AdminAccountResponse::from);
    }

    /**
     * Locks the row first: if a transfer on this account is running right now, the freeze
     * waits for it to commit, and every later transfer sees FROZEN.
     */
    @Transactional
    public AdminAccountResponse freeze(AuthenticatedUser admin, String accountNumber, String reason) {
        Account account = accountRepository.findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(AccountNotFoundException::new);
        account.freeze();
        auditService.record(event(AuditAction.ACCOUNT_FROZEN, admin, accountNumber, reason));
        log.info("Account id={} frozen by admin userId={}", account.getId(), admin.id());
        return AdminAccountResponse.from(account);
    }

    @Transactional
    public AdminAccountResponse unfreeze(AuthenticatedUser admin, String accountNumber, String reason) {
        Account account = accountRepository.findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(AccountNotFoundException::new);
        account.unfreeze();
        auditService.record(event(AuditAction.ACCOUNT_UNFROZEN, admin, accountNumber, reason));
        log.info("Account id={} unfrozen by admin userId={}", account.getId(), admin.id());
        return AdminAccountResponse.from(account);
    }

    public static AuditEvent event(AuditAction action, AuthenticatedUser admin, String accountNumber, String reason) {
        return AuditEvent.of(action).actor(admin)
                .target(AuditTargetType.ACCOUNT, accountNumber)
                .detail("reason", reason == null ? null : reason.strip());
    }
}
