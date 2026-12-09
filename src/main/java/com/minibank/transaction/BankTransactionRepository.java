package com.minibank.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, Long>,
        JpaSpecificationExecutor<BankTransaction> {

    /** Admin search; both accounts are loaded in the same query (no N+1). */
    @Override
    @EntityGraph(attributePaths = {"sourceAccount", "destinationAccount"})
    Page<BankTransaction> findAll(Specification<BankTransaction> spec, Pageable pageable);

    Optional<BankTransaction> findByReference(UUID reference);

    Optional<BankTransaction> findByInitiatedByIdAndIdempotencyKey(Long initiatedById, String idempotencyKey);

    /** Total sent from an account by transfers within [from, to). Used for the daily limit. */
    @Query("""
            select coalesce(sum(t.amount), 0) from BankTransaction t
            where t.sourceAccount.id = :accountId
              and t.type = com.minibank.transaction.TransactionType.TRANSFER
              and t.createdAt >= :from and t.createdAt < :to""")
    BigDecimal sumTransfersFrom(@Param("accountId") Long accountId,
                                @Param("from") Instant from,
                                @Param("to") Instant to);

    /**
     * PostgreSQL advisory lock, released automatically when the transaction ends.
     * Requests with the same user + Idempotency-Key queue up here, so a retry that arrives
     * while the first attempt is still running waits for it and then sees its result,
     * instead of racing it. (The wrapping SELECT count(*) just gives JDBC a normal value
     * to read; pg_advisory_xact_lock itself returns void.)
     */
    @Query(value = "select count(*) from (select pg_advisory_xact_lock(hashtextextended(:lockKey, 0))) as lock",
            nativeQuery = true)
    long lockIdempotencyKey(@Param("lockKey") String lockKey);
}
