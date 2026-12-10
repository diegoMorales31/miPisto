package com.myxpends.repository;

import com.myxpends.entity.BankAccount;
import com.myxpends.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

    /** Accounts whose bank access is still valid. */
    @EntityGraph(attributePaths = "connection")
    List<BankAccount> findByConnectionStatusAndConnectionValidUntilAfter(ConnectionStatus status, Instant now);

    /** Accounts with a stored balance, for the balance card. */
    List<BankAccount> findByBalanceIsNotNullOrderByNameAsc();
}
