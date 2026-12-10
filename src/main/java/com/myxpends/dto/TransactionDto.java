package com.myxpends.dto;

import com.myxpends.entity.Category;
import com.myxpends.entity.Transaction;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionDto(
        Long id,
        LocalDate bookingDate,
        String description,
        String merchant,
        BigDecimal amount,
        String currency,
        Long categoryId,
        String categoryName,
        String categoryColor,
        boolean countsAsSpending,
        boolean manuallyCategorized) {

    public static TransactionDto from(Transaction t) {
        Category c = t.getCategory();
        return new TransactionDto(
                t.getId(),
                t.getBookingDate(),
                t.getDescription(),
                t.getMerchant(),
                t.getAmount(),
                t.getCurrency(),
                c == null ? null : c.getId(),
                c == null ? null : c.getName(),
                c == null ? null : c.getColor(),
                c == null || c.isCountsAsSpending(),
                t.isCategoryManuallySet());
    }

    public boolean isExpense() {
        return amount.signum() < 0;
    }
}
