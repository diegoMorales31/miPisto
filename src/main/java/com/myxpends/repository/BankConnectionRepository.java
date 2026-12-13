package com.myxpends.repository;

import com.myxpends.entity.BankConnection;
import com.myxpends.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BankConnectionRepository extends JpaRepository<BankConnection, Long> {

    Optional<BankConnection> findByState(String state);

    List<BankConnection> findByStatusInAndAspspNameAndAspspCountry(Collection<ConnectionStatus> statuses,
                                                                   String aspspName, String aspspCountry);

    @EntityGraph(attributePaths = "accounts")
    List<BankConnection> findByStatusInOrderByCreatedAtDesc(Collection<ConnectionStatus> statuses);
}
