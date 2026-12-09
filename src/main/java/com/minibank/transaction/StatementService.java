package com.minibank.transaction;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minibank.account.Account;
import com.minibank.account.AccountService;
import com.minibank.common.DateRange;
import com.minibank.common.dto.PageResponse;
import com.minibank.security.AuthenticatedUser;
import com.minibank.transaction.dto.MiniStatementResponse;
import com.minibank.transaction.dto.StatementLine;

/** Read-only views of an account's history. Access rules come from AccountService. */
@Service
public class StatementService {

    static final int MINI_STATEMENT_SIZE = 10;

    private final AccountService accountService;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final TransactionProperties properties;
    private final Clock clock;

    public StatementService(AccountService accountService, LedgerEntryRepository ledgerEntryRepository,
                            TransactionProperties properties, Clock clock) {
        this.accountService = accountService;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Full history, newest first, optionally limited to calendar dates in the bank's time
     * zone (both inclusive). The order is fixed by the query; only page and size are taken
     * from the client.
     */
    @Transactional(readOnly = true)
    public PageResponse<StatementLine> history(AuthenticatedUser caller, String accountNumber,
                                               LocalDate from, LocalDate to, Pageable pageable) {
        Account account = accountService.findAccessibleAccount(caller, accountNumber);
        DateRange range = DateRange.of(from, to, properties.businessTimeZone(), clock);
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return PageResponse.from(
                ledgerEntryRepository.findStatement(account.getId(), range.from(), range.toExclusive(), page),
                StatementLine::from);
    }

    @Transactional(readOnly = true)
    public MiniStatementResponse miniStatement(AuthenticatedUser caller, String accountNumber) {
        Account account = accountService.findAccessibleAccount(caller, accountNumber);
        var lines = ledgerEntryRepository.findLatest(account.getId(), PageRequest.of(0, MINI_STATEMENT_SIZE))
                .stream().map(StatementLine::from).toList();
        return new MiniStatementResponse(account.getAccountNumber(), account.getType(), account.getStatus(),
                account.getCurrency(), account.getBalance(), clock.instant(), lines);
    }
}
