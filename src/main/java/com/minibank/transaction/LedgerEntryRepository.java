package com.minibank.transaction;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Statements are read from the ledger, not from the transactions table: each entry
 * already carries the direction (money in or out) and the balance right after it.
 *
 * <p>{@code join fetch} loads the transaction and both accounts in the same SELECT, so a
 * page of 20 lines is one query instead of 1 + 20 × 3. The separate {@code countQuery}
 * computes the total for pagination without those joins. The index
 * {@code ix_ledger_entries_account_created} serves both.
 */
public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    @Query(value = """
            select e from LedgerEntry e
              join fetch e.transaction t
              left join fetch t.sourceAccount
              left join fetch t.destinationAccount
            where e.account.id = :accountId
              and e.createdAt >= :from and e.createdAt < :to
            order by e.createdAt desc, e.id desc""",
            countQuery = """
            select count(e) from LedgerEntry e
            where e.account.id = :accountId
              and e.createdAt >= :from and e.createdAt < :to""")
    Page<LedgerEntry> findStatement(@Param("accountId") Long accountId,
                                    @Param("from") Instant from,
                                    @Param("to") Instant to,
                                    Pageable pageable);

    /** The most recent entries, newest first; the Pageable only carries the limit. */
    @Query("""
            select e from LedgerEntry e
              join fetch e.transaction t
              left join fetch t.sourceAccount
              left join fetch t.destinationAccount
            where e.account.id = :accountId
            order by e.createdAt desc, e.id desc""")
    List<LedgerEntry> findLatest(@Param("accountId") Long accountId, Pageable limit);
}
