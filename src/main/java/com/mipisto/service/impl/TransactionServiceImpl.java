package com.mipisto.service.impl;

import com.mipisto.dto.CategoryChangeDto;
import com.mipisto.dto.MonthSummaryDto;
import com.mipisto.dto.MonthSummaryDto.MonthTotals;
import com.mipisto.dto.MonthTransactionsDto;
import com.mipisto.dto.TransactionDto;
import com.mipisto.entity.Category;
import com.mipisto.entity.Transaction;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.CategorizationService;
import com.mipisto.service.CategorizationService.LearnedRule;
import com.mipisto.service.TransactionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class TransactionServiceImpl implements TransactionService {

    /** Months shown in the overview trend chart, including the selected one. */
    static final int TREND_MONTHS = 6;

    /** Changes that can still be undone. In memory: Undo is offered for some seconds after the change. */
    private static final int UNDOABLE_CHANGES = 50;

    private record Moved(Long transactionId, Long fromCategoryId, boolean wasManual, Long toCategoryId) {
        static Moved of(Transaction t, Category to) {
            return new Moved(t.getId(), t.getCategory() == null ? null : t.getCategory().getId(),
                    t.isCategoryManuallySet(), to.getId());
        }
    }

    private record Change(List<Moved> moved, LearnedRule learned) {
    }

    private final Map<String, Change> undoable = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Change> eldest) {
            return size() > UNDOABLE_CHANGES;
        }
    });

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
        List<Transaction> transactions = transactionRepository
                .findByBookingDateBetweenOrderByBookingDateDescIdDesc(month.atDay(1), month.atEndOfMonth());
        MonthlyTotals totals = MonthlyTotals.of(transactions);
        return new MonthTransactionsDto(month, transactions.stream().map(TransactionDto::from).toList(),
                totals.spent(), totals.income());
    }

    @Override
    @Transactional(readOnly = true)
    public MonthSummaryDto summarize(YearMonth month) {
        YearMonth first = month.minusMonths(TREND_MONTHS - 1);
        Map<YearMonth, List<Transaction>> byMonth = new LinkedHashMap<>();
        for (YearMonth m = first; !m.isAfter(month); m = m.plusMonths(1)) {
            byMonth.put(m, new ArrayList<>());
        }
        transactionRepository.findByBookingDateBetweenOrderByBookingDateDescIdDesc(first.atDay(1), month.atEndOfMonth())
                .forEach(t -> byMonth.get(YearMonth.from(t.getBookingDate())).add(t));

        List<MonthTotals> trend = byMonth.entrySet().stream()
                .map(e -> {
                    MonthlyTotals totals = MonthlyTotals.of(e.getValue());
                    return new MonthTotals(e.getKey(), totals.spent(), totals.income());
                })
                .toList();
        MonthlyTotals current = MonthlyTotals.of(byMonth.get(month));
        return new MonthSummaryDto(month, current.spent(), current.income(), current.byCategory(), trend,
                MonthlyTotals.otherCurrencies(byMonth.get(month)));
    }

    @Override
    @Transactional
    public CategoryChangeDto updateCategory(Long transactionId, Long categoryId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction", transactionId));
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", categoryId));

        List<Moved> moved = new ArrayList<>();
        moved.add(Moved.of(transaction, category));
        transaction.assignCategoryManually(category);
        Optional<LearnedRule> learned = categorizationService.learnFromCorrection(
                transaction.getDescription(), transaction.getMerchant(), category);

        // Only transactions the rule applies to: nothing else may change because of this correction.
        learned.ifPresent(l -> {
            for (Transaction other : transactionRepository.findByCategoryManuallySetFalse()) {
                if (other == transaction
                        || !categorizationService.matches(l.rule(), other.getDescription(), other.getMerchant())) {
                    continue;
                }
                Category now = categorizationService.categorize(
                        other.getDescription(), other.getMerchant(), other.getAmount());
                if (!sameCategory(now, other.getCategory())) {
                    moved.add(Moved.of(other, now));
                    other.assignCategory(now);
                }
            }
        });
        String undoId = UUID.randomUUID().toString();
        undoable.put(undoId, new Change(moved, learned.orElse(null)));
        return new CategoryChangeDto(TransactionDto.from(transaction), moved.size() - 1, learned.isPresent(), undoId);
    }

    /** By id: one may be a lazy proxy of the other. */
    private static boolean sameCategory(Category a, Category b) {
        return a == b || a != null && b != null && a.getId() != null && a.getId().equals(b.getId());
    }

    @Override
    @Transactional
    public void undoCategoryChange(String undoId) {
        Change change = undoable.remove(undoId);
        if (change == null) {
            throw new ResourceNotFoundException("Category change", undoId);
        }
        if (change.learned() != null) {
            categorizationService.forget(change.learned());
        }
        boolean corrected = true; // the first is the one changed by hand, the rest followed it
        for (Moved m : change.moved()) {
            boolean manual = corrected;
            transactionRepository.findById(m.transactionId())
                    .filter(t -> t.isCategoryManuallySet() == manual && t.getCategory() != null
                            && t.getCategory().getId().equals(m.toCategoryId()))
                    .ifPresent(t -> t.restoreCategory(m.fromCategoryId() == null ? null
                            : categoryRepository.getReferenceById(m.fromCategoryId()), m.wasManual()));
            corrected = false;
        }
    }
}
