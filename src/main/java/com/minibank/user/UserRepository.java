package com.minibank.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/**
 * Spring Data writes the implementation of this interface at startup.
 * JpaRepository already gives save, findById, findAll(Pageable), count, ...
 * The two methods below are "derived queries": Spring reads the method name
 * and generates {@code SELECT ... FROM users WHERE email = ?} for us.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * Loads the user and locks the row ({@code SELECT ... FOR UPDATE}) until the
     * transaction ends. Opening an account locks its owner first, so two simultaneous
     * "open account" requests from one customer run one after the other and cannot
     * both slip past the maximum-accounts check.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);
}
