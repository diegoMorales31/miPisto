package com.mipisto.repository;

import com.mipisto.entity.BudgetSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetSettingsRepository extends JpaRepository<BudgetSettings, Short> {
}
