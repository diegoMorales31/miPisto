package com.mipisto.repository;

import com.mipisto.entity.BudgetSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface BudgetSettingsRepository extends JpaRepository<BudgetSettings, Short> {

    /** Holds the row until the current database transaction ends; others asking for it wait. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from BudgetSettings s where s.id = :id")
    Optional<BudgetSettings> lock(short id);
}
