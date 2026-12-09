package com.minibank.audit;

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
import com.minibank.transaction.TransactionProperties;

import jakarta.persistence.criteria.Predicate;

/** Admin search over the audit log (read-only; the log itself is append-only). */
@Service
public class AuditQueryService {

    private final AuditLogRepository repository;
    private final TransactionProperties properties;
    private final Clock clock;

    public AuditQueryService(AuditLogRepository repository, TransactionProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(Long actorUserId, AuditAction action, AuditOutcome outcome,
                                                 String targetId, LocalDate from, LocalDate to, Pageable pageable) {
        DateRange range = DateRange.of(from, to, properties.businessTimeZone(), clock);
        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            where.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), range.from()));
            where.add(cb.lessThan(root.get("occurredAt"), range.toExclusive()));
            if (actorUserId != null) {
                where.add(cb.equal(root.get("actorUserId"), actorUserId));
            }
            if (action != null) {
                where.add(cb.equal(root.get("action"), action));
            }
            if (outcome != null) {
                where.add(cb.equal(root.get("outcome"), outcome));
            }
            if (targetId != null) {
                where.add(cb.equal(root.get("targetId"), targetId));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        Pageable page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        return PageResponse.from(repository.findAll(spec, page), AuditLogResponse::from);
    }
}
