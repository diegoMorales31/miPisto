package com.myxpends.service.impl;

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
import java.util.List;

@Service
public class TransactionServiceImpl implements TransactionService {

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

        BigDecimal spent = transactions.stream()
                .filter(t -> t.isExpense() && t.countsAsSpending())
                .map(TransactionDto::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .negate();
        BigDecimal income = transactions.stream()
                .filter(t -> !t.isExpense())
                .map(TransactionDto::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new MonthTransactionsDto(month, transactions, spent, income);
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
