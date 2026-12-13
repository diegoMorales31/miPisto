package com.myxpends.repository;

import com.myxpends.entity.BankAccount;
import com.myxpends.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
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
}
