package com.minibank.account;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/**
 * Database access for accounts. "OwnerId" in a method name means the path
 * {@code account.owner.id}, i.e. the user_id column.
 */
public interface AccountRepository extends JpaRepository<Account, Long> {

    /** Any account by number. Only for admins; customers use the owner-scoped query below. */
    Optional<Account> findByAccountNumber(String accountNumber);

    /**
     * The account only if it belongs to this owner. Ownership is part of the WHERE clause,
     * so another customer's account is simply "not found".
     */
    Optional<Account> findByAccountNumberAndOwnerId(String accountNumber, Long ownerId);

    List<Account> findByOwnerIdOrderByCreatedAtAsc(Long ownerId);

    long countByOwnerIdAndStatusNot(Long ownerId, AccountStatus status);

    boolean existsByAccountNumber(String accountNumber);

    /** Just the internal id, without loading or locking the row. */
    @Query("select a.id from Account a where a.accountNumber = :accountNumber")
    Optional<Long> findIdByAccountNumber(@Param("accountNumber") String accountNumber);

    @Query("select a.id from Account a where a.accountNumber = :accountNumber and a.owner.id = :ownerId")
    Optional<Long> findIdByAccountNumberAndOwnerId(@Param("accountNumber") String accountNumber,
                                                   @Param("ownerId") Long ownerId);

    /**
     * Loads and locks one account ({@code SELECT ... FOR UPDATE}). Money movements lock
     * every account they touch, always in ascending id order (see TransactionService).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") Long id);

    /**
     * Same as findByAccountNumberAndOwnerId, but with {@code SELECT ... FOR UPDATE}: other
     * transactions that want to change this row wait until we commit. Used when closing,
     * so a deposit cannot slip in between "balance is zero" and "mark as closed".
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.accountNumber = :accountNumber and a.owner.id = :ownerId")
    Optional<Account> findOwnedForUpdate(@Param("accountNumber") String accountNumber,
                                         @Param("ownerId") Long ownerId);
}
