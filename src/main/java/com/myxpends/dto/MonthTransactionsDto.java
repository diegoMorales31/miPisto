package com.myxpends.dto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Transactions of one month plus its totals. totalSpent is positive (e.g. 1234.56 = 1.234,56 spent). */
public record MonthTransactionsDto(
        YearMonth month,
        List<TransactionDto> transactions,
        BigDecimal totalSpent,
        BigDecimal totalIncome) {
}
