package com.myxpends.repository;

import com.myxpends.entity.Transaction;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    @EntityGraph(attributePaths = "category")
    List<Transaction> findByBookingDateBetweenOrderByBookingDateDescIdDesc(LocalDate from, LocalDate to);

    boolean existsBySourceAndExternalId(String source, String externalId);

    List<Transaction> findByCategoryManuallySetFalse();
}
