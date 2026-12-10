package com.myxpends.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "category")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    /** Hex colour used by the charts, e.g. {@code #4CAF50}. */
    @Column(nullable = false, length = 7)
    private String color;

    /** False for categories such as Income or Transfers, which are left out of spending percentages. */
    @Column(name = "counts_as_spending", nullable = false)
    private boolean countsAsSpending = true;

    protected Category() {
    }

    public Category(String name, String color, boolean countsAsSpending) {
        this.name = name;
        this.color = color;
        this.countsAsSpending = countsAsSpending;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public boolean isCountsAsSpending() {
        return countsAsSpending;
    }

    public void setCountsAsSpending(boolean countsAsSpending) {
        this.countsAsSpending = countsAsSpending;
    }
}
