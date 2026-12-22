package com.mipisto.entity;

import com.mipisto.exception.PlanException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;

/** Something the user is saving for ("My plans"): a target, the money set apart so far, an optional due date. */
@Entity
@Table(name = "saving_plan")
public class SavingPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "target_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal targetAmount;

    @Column(name = "saved_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal savedAmount = BigDecimal.ZERO;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Goes up with every change, so an edit form opened before it can be recognised. */
    @Version
    @Column(nullable = false)
    private long version;

    protected SavingPlan() {
    }

    public SavingPlan(String name, BigDecimal targetAmount, BigDecimal savedAmount, LocalDate dueDate, Instant now) {
        this.createdAt = now;
        update(name, targetAmount, savedAmount, dueDate, now);
    }

    public void update(String name, BigDecimal targetAmount, BigDecimal savedAmount, LocalDate dueDate, Instant now) {
        if (savedAmount.signum() < 0) {
            throw new PlanException("The amount set apart cannot be negative.");
        }
        this.name = name;
        this.targetAmount = targetAmount;
        this.savedAmount = savedAmount;
        this.dueDate = dueDate;
        this.updatedAt = now;
    }

    /** Adds money set apart (positive) or takes some out (negative); never below zero. */
    public void addMoney(BigDecimal amount, Instant now) {
        BigDecimal result = savedAmount.add(amount);
        if (result.signum() < 0) {
            throw new PlanException("You can take out at most " + savedAmount.setScale(2, RoundingMode.HALF_UP).toPlainString()
                    + " €, the amount set apart for this plan.");
        }
        this.savedAmount = result;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public BigDecimal getTargetAmount() { return targetAmount; }
    public BigDecimal getSavedAmount() { return savedAmount; }
    public LocalDate getDueDate() { return dueDate; }
    public Instant getCreatedAt() { return createdAt; }
    public long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
