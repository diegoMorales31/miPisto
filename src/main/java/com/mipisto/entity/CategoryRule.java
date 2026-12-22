package com.mipisto.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/** "If a transaction's text contains {@code keyword}, it belongs to {@code category}." */
@Entity
@Table(name = "category_rule")
public class CategoryRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Stored normalized: upper case, no accents, no tokens containing digits. */
    @Column(nullable = false, unique = true, length = 100)
    private String keyword;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    /** The category of a built-in rule, kept while the user's own choice replaces it; null on learned rules. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_category_id")
    private Category defaultCategory;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RuleSource source;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CategoryRule() {
    }

    public CategoryRule(String keyword, Category category, RuleSource source) {
        this.keyword = keyword;
        this.category = category;
        this.source = source;
        this.defaultCategory = source == RuleSource.SYSTEM ? category : null;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void reassign(Category category, RuleSource source) {
        this.category = category;
        this.source = source;
    }

    public boolean isBuiltIn() {
        return defaultCategory != null;
    }

    public void restoreDefault() {
        reassign(defaultCategory, RuleSource.SYSTEM);
    }

    public Long getId() {
        return id;
    }

    public String getKeyword() {
        return keyword;
    }

    public Category getCategory() {
        return category;
    }

    public RuleSource getSource() {
        return source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
