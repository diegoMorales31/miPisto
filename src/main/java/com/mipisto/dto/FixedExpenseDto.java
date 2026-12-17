package com.mipisto.dto;

import com.mipisto.entity.Category;
import com.mipisto.entity.FixedExpense;

import java.math.BigDecimal;

public record FixedExpenseDto(
        Long id,
        String name,
        BigDecimal amount,
        Long categoryId,
        String categoryName,
        String categoryColor,
        Short dayOfMonth) {

    public static FixedExpenseDto from(FixedExpense e) {
        Category c = e.getCategory();
        return new FixedExpenseDto(e.getId(), e.getName(), e.getAmount(),
                c == null ? null : c.getId(), c == null ? null : c.getName(), c == null ? null : c.getColor(),
                e.getDayOfMonth());
    }
}
