package com.myxpends.repository;

import com.myxpends.entity.SavingPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;

public interface SavingPlanRepository extends JpaRepository<SavingPlan, Long> {

    /** Total set apart across all plans (0 when there are none). */
    @Query("select coalesce(sum(p.savedAmount), 0) from SavingPlan p")
    BigDecimal totalSaved();
}
