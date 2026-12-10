package com.myxpends.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Figures for the overview charts. Amounts are positive (spent 12.30 = 12,30 spent).
 *
 * @param byCategory spending of the month per category, largest first; categories with nothing spent are left out
 * @param trend      spent and income of the selected month and the five before it, oldest first
 */
public record MonthSummaryDto(
        YearMonth month,
        BigDecimal spent,
        BigDecimal income,
        List<CategoryTotal> byCategory,
        List<MonthTotals> trend) {

    public record CategoryTotal(Long categoryId, String name, String color, BigDecimal amount) {
    }

    public record MonthTotals(YearMonth month, BigDecimal spent, BigDecimal income) {
    }

    /** Income minus spent; sent to the frontend as "net". */
    @JsonProperty("net")
    public BigDecimal net() {
        return income.subtract(spent);
    }
}
