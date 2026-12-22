package com.mipisto.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One bank movement. Negative amount = money spent, positive = money received.
 * (source, externalId) identifies it at the bank, so re-syncing never creates duplicates.
 */
@Entity
@Table(name = "transactions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"source", "external_id"}))
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String source;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false, length = 500)
    private String description;

    private String merchant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    /** True once the user picked the category by hand; automatic re-categorization then leaves it alone. */
    @Column(name = "category_manually_set", nullable = false)
    private boolean categoryManuallySet;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Transaction() {
    }

    public Transaction(String source, String externalId, LocalDate bookingDate, BigDecimal amount,
                       String currency, String description, String merchant) {
        this.source = source;
        this.externalId = externalId;
        this.bookingDate = bookingDate;
        this.amount = amount;
        this.currency = currency;
        this.description = description;
        this.merchant = merchant;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    /** Category chosen by the rules. */
    public void assignCategory(Category category) {
        this.category = category;
    }

    /** Category chosen by the user. */
    public void assignCategoryManually(Category category) {
        this.category = category;
        this.categoryManuallySet = true;
    }

    /** Puts back an earlier choice (undo). */
    public void restoreCategory(Category category, boolean manuallySet) {
        this.category = category;
        this.categoryManuallySet = manuallySet;
    }

    public Long getId() {
        return id;
    }

    public String getSource() {
        return source;
    }

    public String getExternalId() {
        return externalId;
    }

    public LocalDate getBookingDate() {
        return bookingDate;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDescription() {
        return description;
    }

    public String getMerchant() {
        return merchant;
    }

    public Category getCategory() {
        return category;
    }

    public boolean isCategoryManuallySet() {
        return categoryManuallySet;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
