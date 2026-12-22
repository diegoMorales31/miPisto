package com.mipisto.repository;

import com.mipisto.entity.BankAccount;
import com.mipisto.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

    /** Accounts of connections in the given states (active or expired), with their connection loaded. */
    @EntityGraph(attributePaths = "connection")
    List<BankAccount> findByConnectionStatusIn(Collection<ConnectionStatus> statuses);

    /** Accounts whose bank access is still valid. */
    @EntityGraph(attributePaths = "connection")
    List<BankAccount> findByConnectionStatusAndConnectionValidUntilAfter(ConnectionStatus status, Instant now);

    /**
     * Accounts with a stored balance whose connection is current (active, or ended by the bank and waiting
     * to be reconnected). Accounts of replaced connections are left out, or a reconnect would count twice.
     */
    @EntityGraph(attributePaths = "connection")
    List<BankAccount> findByBalanceIsNotNullAndConnectionStatusInOrderByNameAsc(Collection<ConnectionStatus> statuses);

    /** Stores a freshly fetched balance; runs in the caller's (short) transaction. */
    @Modifying
    @Query("update BankAccount a set a.balance = :balance, a.balanceCurrency = :currency, a.balanceUpdatedAt = :at "
            + "where a.id = :id")
    int updateBalance(@Param("id") Long id, @Param("balance") BigDecimal balance,
                      @Param("currency") String currency, @Param("at") Instant at);

    /** The account's transactions are stored up to {@code day}. */
    @Modifying
    @Transactional
    @Query("update BankAccount a set a.lastSyncedOn = :day where a.id = :id")
    int markSynced(@Param("id") Long id, @Param("day") LocalDate day);
}
