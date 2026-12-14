package com.mipisto.service;

import com.mipisto.dto.MonthSummaryDto;
import com.mipisto.dto.MonthTransactionsDto;
import com.mipisto.dto.TransactionDto;

import java.time.YearMonth;

public interface TransactionService {

    MonthTransactionsDto findByMonth(YearMonth month);

    /** Spending per category for the month, plus spent/income for it and the five months before. */
    MonthSummaryDto summarize(YearMonth month);

    /** Sets the category by hand, learns a rule from it and re-applies the rules to automatic transactions. */
    TransactionDto updateCategory(Long transactionId, Long categoryId);
}
