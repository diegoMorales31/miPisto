package com.mipisto.dto;

import java.math.BigDecimal;

/**
 * One spending category in "My budget".
 *
 * @param limit         what the user expects to spend besides fixed expenses; null when not set
 * @param fixed         fixed expenses in this category
 * @param planned       fixed + limit; null when neither is set
 * @param spent         actually spent this month (fixed payments included, as they arrive from the bank)
 * @param averageSpent  monthly average over the three months before, to suggest a limit
 * @param percent       spent / planned in whole percent (may pass 100); null without a plan or when it is 0
 */
public record CategoryBudgetDto(
        Long categoryId,
        String name,
        String color,
        BigDecimal limit,
        BigDecimal fixed,
        BigDecimal planned,
        BigDecimal spent,
        BigDecimal averageSpent,
        Integer percent,
        Status status) {

    /** OK below 80 %, WARNING from 80 % up to the plan, OVER past it; NO_BUDGET without a plan. */
    public enum Status { OK, WARNING, OVER, NO_BUDGET }
}
