package com.mipisto.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** The single row of budget settings ({@link #ID}): the monthly income the user expects. */
@Entity
@Table(name = "budget_settings")
public class BudgetSettings {

    public static final short ID = 1;

    @Id
    private Short id;

    /** Null until the user answers the question. */
    @Column(name = "expected_income", precision = 15, scale = 2)
    private BigDecimal expectedIncome;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BudgetSettings() {
    }

    public void setExpectedIncome(BigDecimal expectedIncome, Instant now) {
        this.expectedIncome = expectedIncome;
        this.updatedAt = now;
    }

    public BigDecimal getExpectedIncome() {
        return expectedIncome;
    }
}
