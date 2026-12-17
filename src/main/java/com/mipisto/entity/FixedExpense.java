package com.mipisto.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** Something paid every month (rent, a subscription…), counted in the budget of its category. */
@Entity
@Table(name = "fixed_expense")
public class FixedExpense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    /** Positive: 600.00 = 600 € paid each month. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    /** Optional; without one it counts only in the budget total. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    /** Day of the month it is usually paid (1–31), if the user knows it. */
    @Column(name = "day_of_month")
    private Short dayOfMonth;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FixedExpense() {
    }

    public FixedExpense(String name, BigDecimal amount, Category category, Short dayOfMonth, Instant now) {
        this.createdAt = now;
        update(name, amount, category, dayOfMonth, now);
    }

    public void update(String name, BigDecimal amount, Category category, Short dayOfMonth, Instant now) {
        this.name = name;
        this.amount = amount;
        this.category = category;
        this.dayOfMonth = dayOfMonth;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public BigDecimal getAmount() { return amount; }
    public Category getCategory() { return category; }
    public Short getDayOfMonth() { return dayOfMonth; }
    public Instant getCreatedAt() { return createdAt; }
}
