package com.myxpends.service;

import com.myxpends.dto.MonthTransactionsDto;
import com.myxpends.dto.TransactionDto;

import java.time.YearMonth;

public interface TransactionService {

    MonthTransactionsDto findByMonth(YearMonth month);

    /** Sets the category by hand, learns a rule from it and re-applies the rules to automatic transactions. */
    TransactionDto updateCategory(Long transactionId, Long categoryId);
}
