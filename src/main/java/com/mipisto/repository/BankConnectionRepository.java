package com.mipisto.repository;

import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BankConnectionRepository extends JpaRepository<BankConnection, Long> {

    Optional<BankConnection> findByState(String state);

    List<BankConnection> findByStatusInAndAspspNameAndAspspCountry(Collection<ConnectionStatus> statuses,
                                                                   String aspspName, String aspspCountry);

    @EntityGraph(attributePaths = "accounts")
    List<BankConnection> findByStatusInOrderByCreatedAtDesc(Collection<ConnectionStatus> statuses);

    /**
     * The bank ended access early. A direct update in its own short transaction, so callers that talk to the
     * bank outside any transaction (sync, balances) still record it. Only an active connection changes.
     */
    @Modifying
    @Transactional
    @Query("update BankConnection c set c.status = com.mipisto.entity.ConnectionStatus.EXPIRED "
            + "where c.id = :id and c.status = com.mipisto.entity.ConnectionStatus.ACTIVE")
    int markExpired(@Param("id") Long id);

    /** The user disconnected the bank; only a connection shown on the Bank page (active or expired) changes. */
    @Modifying
    @Transactional
    @Query("update BankConnection c set c.status = com.mipisto.entity.ConnectionStatus.DISCONNECTED "
            + "where c.id = :id and c.status in (com.mipisto.entity.ConnectionStatus.ACTIVE, "
            + "com.mipisto.entity.ConnectionStatus.EXPIRED)")
    int markDisconnected(@Param("id") Long id);
}
