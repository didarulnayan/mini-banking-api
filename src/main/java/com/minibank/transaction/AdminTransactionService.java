package com.minibank.transaction;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minibank.common.DateRange;
import com.minibank.common.dto.PageResponse;
import com.minibank.transaction.dto.AdminTransactionResponse;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Bank-wide view of all transactions, with optional filters. Admin only. */
@Service
public class AdminTransactionService {

    private final BankTransactionRepository repository;
    private final TransactionProperties properties;
    private final Clock clock;

    public AdminTransactionService(BankTransactionRepository repository, TransactionProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminTransactionResponse> search(String accountNumber, TransactionType type,
                                                         LocalDate from, LocalDate to, Pageable pageable) {
        DateRange range = DateRange.of(from, to, properties.businessTimeZone(), clock);
        Specification<BankTransaction> spec = (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            where.add(cb.greaterThanOrEqualTo(root.get("createdAt"), range.from()));
            where.add(cb.lessThan(root.get("createdAt"), range.toExclusive()));
            if (type != null) {
                where.add(cb.equal(root.get("type"), type));
            }
            if (accountNumber != null) {
                // money left OR arrived in this account (LEFT joins: one side is null for deposits/withdrawals)
                var source = root.join("sourceAccount", JoinType.LEFT);
                var destination = root.join("destinationAccount", JoinType.LEFT);
                where.add(cb.or(cb.equal(source.get("accountNumber"), accountNumber),
                                cb.equal(destination.get("accountNumber"), accountNumber)));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return PageResponse.from(repository.findAll(spec, page), AdminTransactionResponse::from);
    }
}
