package com.mipisto.service;

import com.mipisto.dto.BudgetDto;
import com.mipisto.dto.FixedExpenseDto;
import com.mipisto.dto.FixedExpenseRequest;

import java.math.BigDecimal;
import java.time.YearMonth;

/** "My budget": one standing monthly budget (income, fixed expenses, category limits) checked against a month. */
public interface BudgetService {

    BudgetDto forMonth(YearMonth month);

    /** Null clears the answer. */
    void setExpectedIncome(BigDecimal amount);

    /** Limit for a spending category, besides its fixed expenses; null removes it. */
    void setCategoryLimit(Long categoryId, BigDecimal limit);

    FixedExpenseDto createFixedExpense(FixedExpenseRequest request);

    FixedExpenseDto updateFixedExpense(Long id, FixedExpenseRequest request);

    void deleteFixedExpense(Long id);
}
