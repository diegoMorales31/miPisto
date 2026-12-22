package com.mipisto.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * Figures for the overview charts. Amounts are in euros and positive (spent 12.30 = 12,30 spent).
 *
 * @param byCategory spending of the month per category after refunds, largest first; negative when more was
 *                   refunded than spent, and left out when it is zero
 * @param trend      spent and income of the selected month and the five before it, oldest first
 * @param otherCurrencies the month's totals in every other currency; never part of the figures above
 */
public record MonthSummaryDto(
        YearMonth month,
        BigDecimal spent,
        BigDecimal income,
        List<CategoryTotal> byCategory,
        List<MonthTotals> trend,
        List<CurrencyTotals> otherCurrencies) {

    public record CategoryTotal(Long categoryId, String name, String color, BigDecimal amount) {
    }

    public record MonthTotals(YearMonth month, BigDecimal spent, BigDecimal income) {
    }

    public record CurrencyTotals(String currency, BigDecimal spent, BigDecimal income) {
    }

    /** Income minus spent; sent to the frontend as "net". */
    @JsonProperty("net")
    public BigDecimal net() {
        return income.subtract(spent);
    }
}
