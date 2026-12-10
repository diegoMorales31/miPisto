package com.myxpends.service.impl;

import com.myxpends.dto.MonthSummaryDto;
import com.myxpends.dto.MonthSummaryDto.CategoryTotal;
import com.myxpends.dto.MonthSummaryDto.MonthTotals;
import com.myxpends.dto.MonthTransactionsDto;
import com.myxpends.dto.TransactionDto;
import com.myxpends.entity.Category;
import com.myxpends.entity.Transaction;
import com.myxpends.exception.ResourceNotFoundException;
import com.myxpends.repository.CategoryRepository;
import com.myxpends.repository.TransactionRepository;
import com.myxpends.service.CategorizationService;
import com.myxpends.service.TransactionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TransactionServiceImpl implements TransactionService {

    /** Months shown in the overview trend chart, including the selected one. */
    static final int TREND_MONTHS = 6;

    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final CategorizationService categorizationService;

    public TransactionServiceImpl(TransactionRepository transactionRepository,
                                  CategoryRepository categoryRepository,
                                  CategorizationService categorizationService) {
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
        this.categorizationService = categorizationService;
    }

    @Override
    @Transactional(readOnly = true)
    public MonthTransactionsDto findByMonth(YearMonth month) {
        List<TransactionDto> transactions = transactionRepository
                .findByBookingDateBetweenOrderByBookingDateDescIdDesc(month.atDay(1), month.atEndOfMonth())
                .stream().map(TransactionDto::from).toList();

        return new MonthTransactionsDto(month, transactions, spent(transactions), income(transactions));
    }

    @Override
    @Transactional(readOnly = true)
    public MonthSummaryDto summarize(YearMonth month) {
        YearMonth first = month.minusMonths(TREND_MONTHS - 1);
        List<TransactionDto> all = transactionRepository
                .findByBookingDateBetweenOrderByBookingDateDescIdDesc(first.atDay(1), month.atEndOfMonth())
                .stream().map(TransactionDto::from).toList();

        Map<YearMonth, List<TransactionDto>> byMonth = new LinkedHashMap<>();
        for (YearMonth m = first; !m.isAfter(month); m = m.plusMonths(1)) {
            byMonth.put(m, new ArrayList<>());
        }
        all.forEach(t -> byMonth.get(YearMonth.from(t.bookingDate())).add(t));

        List<MonthTotals> trend = byMonth.entrySet().stream()
                .map(e -> new MonthTotals(e.getKey(), spent(e.getValue()), income(e.getValue())))
                .toList();

        List<TransactionDto> current = byMonth.get(month);
        Map<Long, CategoryTotal> perCategory = new LinkedHashMap<>();
        for (TransactionDto t : current) {
            if (!isSpending(t)) {
                continue;
            }
            perCategory.merge(t.categoryId(),
                    new CategoryTotal(t.categoryId(), t.categoryName() != null ? t.categoryName() : "Uncategorized",
                            t.categoryColor() != null ? t.categoryColor() : "#9E9E9E", t.amount().negate()),
                    (a, b) -> new CategoryTotal(a.categoryId(), a.name(), a.color(), a.amount().add(b.amount())));
        }
        List<CategoryTotal> byCategory = perCategory.values().stream()
                .sorted(Comparator.comparing(CategoryTotal::amount).reversed())
                .toList();

        return new MonthSummaryDto(month, spent(current), income(current), byCategory, trend);
    }

    private static boolean isSpending(TransactionDto t) {
        return t.isExpense() && t.countsAsSpending();
    }

    /** Money out in spending categories, as a positive number. */
    private static BigDecimal spent(List<TransactionDto> transactions) {
        return transactions.stream()
                .filter(TransactionServiceImpl::isSpending)
                .map(TransactionDto::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .negate();
    }

    private static BigDecimal income(List<TransactionDto> transactions) {
        return transactions.stream()
                .filter(t -> !t.isExpense())
                .map(TransactionDto::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    @Transactional
    public TransactionDto updateCategory(Long transactionId, Long categoryId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction", transactionId));
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", categoryId));

        transaction.assignCategoryManually(category);
        categorizationService.learnFromCorrection(transaction.getDescription(), transaction.getMerchant(), category);

        // The new rule may also apply to transactions that were categorized automatically.
        for (Transaction other : transactionRepository.findByCategoryManuallySetFalse()) {
            other.assignCategory(categorizationService.categorize(
                    other.getDescription(), other.getMerchant(), other.getAmount()));
        }
        return TransactionDto.from(transaction);
    }
}
