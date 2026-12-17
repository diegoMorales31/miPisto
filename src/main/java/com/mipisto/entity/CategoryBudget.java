package com.mipisto.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** What the user expects to spend per month in a category, besides that category's fixed expenses. */
@Entity
@Table(name = "category_budget")
public class CategoryBudget {

    @Id
    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "monthly_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal monthlyLimit;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CategoryBudget() {
    }

    public CategoryBudget(Long categoryId, BigDecimal monthlyLimit, Instant now) {
        this.categoryId = categoryId;
        setMonthlyLimit(monthlyLimit, now);
    }

    public void setMonthlyLimit(BigDecimal monthlyLimit, Instant now) {
        this.monthlyLimit = monthlyLimit;
        this.updatedAt = now;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public BigDecimal getMonthlyLimit() {
        return monthlyLimit;
    }
}
