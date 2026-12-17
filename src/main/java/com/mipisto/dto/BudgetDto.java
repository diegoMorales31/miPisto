package com.mipisto.dto;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/**
 * "My budget" for one month. Amounts are positive (spent 12.30 = 12,30 spent).
 *
 * @param expectedIncome  what the user expects to earn per month; null until answered
 * @param suggestedIncome average income of the three months before {@code month}, to propose an answer
 * @param fixedTotal      all fixed expenses, with or without a category
 * @param limitsTotal     all category limits (the variable part)
 * @param planned         fixedTotal + limitsTotal: everything the budget expects to go out
 * @param unassigned      expectedIncome − planned; negative when the budget asks for more than comes in;
 *                        null without an expected income
 * @param spent           spent this month in spending categories, as on the overview
 * @param categories      every spending category, budgeted ones first (largest planned first)
 */
public record BudgetDto(
        YearMonth month,
        BigDecimal expectedIncome,
        BigDecimal suggestedIncome,
        BigDecimal fixedTotal,
        BigDecimal limitsTotal,
        BigDecimal planned,
        BigDecimal unassigned,
        BigDecimal spent,
        List<CategoryBudgetDto> categories,
        List<FixedExpenseDto> fixedExpenses) {
}
