package com.mipisto.service.impl;

import com.mipisto.dto.BudgetDto;
import com.mipisto.dto.CategoryBudgetDto;
import com.mipisto.dto.CategoryBudgetDto.Status;
import com.mipisto.dto.FixedExpenseDto;
import com.mipisto.dto.FixedExpenseRequest;
import com.mipisto.entity.BudgetSettings;
import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryBudget;
import com.mipisto.entity.FixedExpense;
import com.mipisto.entity.Transaction;
import com.mipisto.exception.BudgetException;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.repository.BudgetSettingsRepository;
import com.mipisto.repository.CategoryBudgetRepository;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.FixedExpenseRepository;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.BudgetService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Spending is counted as on the overview: money out in categories that count as spending. A category's
 * plan is its fixed expenses plus its limit, and its spending includes those fixed payments as they
 * arrive from the bank, so nothing is counted twice.
 */
@Service
public class BudgetServiceImpl implements BudgetService {

    /** Months before the selected one averaged for the suggestions. */
    static final int AVERAGE_MONTHS = 3;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int WARNING_PERCENT = 80;

    private final BudgetSettingsRepository settingsRepository;
    private final CategoryBudgetRepository categoryBudgetRepository;
    private final FixedExpenseRepository fixedExpenseRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final Clock clock;

    public BudgetServiceImpl(BudgetSettingsRepository settingsRepository,
                             CategoryBudgetRepository categoryBudgetRepository,
                             FixedExpenseRepository fixedExpenseRepository,
                             CategoryRepository categoryRepository,
                             TransactionRepository transactionRepository,
                             Clock clock) {
        this.settingsRepository = settingsRepository;
        this.categoryBudgetRepository = categoryBudgetRepository;
        this.fixedExpenseRepository = fixedExpenseRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public BudgetDto forMonth(YearMonth month) {
        YearMonth first = month.minusMonths(AVERAGE_MONTHS);
        List<Transaction> transactions = transactionRepository
                .findByBookingDateBetweenOrderByBookingDateDescIdDesc(first.atDay(1), month.atEndOfMonth());

        Map<Long, BigDecimal> spentNow = new HashMap<>();
        Map<Long, BigDecimal> spentBefore = new HashMap<>();
        BigDecimal spent = BigDecimal.ZERO;
        BigDecimal incomeBefore = BigDecimal.ZERO;
        for (Transaction t : transactions) {
            boolean current = YearMonth.from(t.getBookingDate()).equals(month);
            if (t.getAmount().signum() > 0) {
                if (!current) {
                    incomeBefore = incomeBefore.add(t.getAmount());
                }
                continue;
            }
            Category c = t.getCategory();
            if (c != null && !c.isCountsAsSpending()) {
                continue;
            }
            BigDecimal out = t.getAmount().negate();
            if (current) {
                spent = spent.add(out);
                if (c != null) {
                    spentNow.merge(c.getId(), out, BigDecimal::add);
                }
            } else if (c != null) {
                spentBefore.merge(c.getId(), out, BigDecimal::add);
            }
        }

        List<FixedExpense> fixedExpenses = fixedExpenseRepository.findAllByOrderByAmountDescNameAsc();
        Map<Long, BigDecimal> fixedByCategory = fixedExpenses.stream()
                .filter(e -> e.getCategory() != null)
                .collect(Collectors.toMap(e -> e.getCategory().getId(), FixedExpense::getAmount, BigDecimal::add));
        BigDecimal fixedTotal = sum(fixedExpenses.stream().map(FixedExpense::getAmount).toList());

        Map<Long, BigDecimal> limits = categoryBudgetRepository.findAll().stream()
                .collect(Collectors.toMap(CategoryBudget::getCategoryId, CategoryBudget::getMonthlyLimit));

        List<CategoryBudgetDto> categories = categoryRepository.findAllByOrderByNameAsc().stream()
                .filter(Category::isCountsAsSpending)
                .map(c -> category(c, limits.get(c.getId()), fixedByCategory.get(c.getId()),
                        spentNow.getOrDefault(c.getId(), BigDecimal.ZERO),
                        average(spentBefore.getOrDefault(c.getId(), BigDecimal.ZERO))))
                .sorted(Comparator.comparing((CategoryBudgetDto c) -> c.planned() == null)
                        .thenComparing(CategoryBudgetDto::planned, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(CategoryBudgetDto::name))
                .toList();

        // Only limits on categories still counted as spending, the same ones listed above.
        BigDecimal limitsTotal = sum(categories.stream().map(CategoryBudgetDto::limit).filter(Objects::nonNull).toList());
        BigDecimal planned = fixedTotal.add(limitsTotal);
        BigDecimal expectedIncome = settings().getExpectedIncome();

        return new BudgetDto(month, expectedIncome, average(incomeBefore), fixedTotal, limitsTotal, planned,
                expectedIncome == null ? null : expectedIncome.subtract(planned), spent, categories,
                fixedExpenses.stream().map(FixedExpenseDto::from).toList());
    }

    static CategoryBudgetDto category(Category c, BigDecimal limit, BigDecimal fixed, BigDecimal spent,
                                      BigDecimal average) {
        BigDecimal fixedAmount = fixed == null ? BigDecimal.ZERO : fixed;
        BigDecimal planned = limit == null && fixed == null ? null
                : fixedAmount.add(limit == null ? BigDecimal.ZERO : limit);
        Integer percent = planned == null || planned.signum() == 0 ? null
                : spent.multiply(HUNDRED).divide(planned, 0, RoundingMode.FLOOR).intValue();
        Status status;
        if (planned == null) {
            status = Status.NO_BUDGET;
        } else if (spent.compareTo(planned) > 0) {
            status = Status.OVER;
        } else if (percent != null && percent >= WARNING_PERCENT) {
            status = Status.WARNING;
        } else {
            status = Status.OK;
        }
        return new CategoryBudgetDto(c.getId(), c.getName(), c.getColor(), limit, fixedAmount, planned, spent,
                average, percent, status);
    }

    @Override
    @Transactional
    public void setExpectedIncome(BigDecimal amount) {
        settings().setExpectedIncome(amount, clock.instant());
    }

    @Override
    @Transactional
    public void setCategoryLimit(Long categoryId, BigDecimal limit) {
        spendingCategory(categoryId);
        if (limit == null) {
            categoryBudgetRepository.deleteById(categoryId);
            return;
        }
        categoryBudgetRepository.findById(categoryId).ifPresentOrElse(
                b -> b.setMonthlyLimit(limit, clock.instant()),
                () -> categoryBudgetRepository.save(new CategoryBudget(categoryId, limit, clock.instant())));
    }

    @Override
    @Transactional
    public FixedExpenseDto createFixedExpense(FixedExpenseRequest request) {
        FixedExpense expense = new FixedExpense(request.name().trim(), request.amount(),
                optionalCategory(request.categoryId()), request.dayOfMonth(), clock.instant());
        return FixedExpenseDto.from(fixedExpenseRepository.save(expense));
    }

    @Override
    @Transactional
    public FixedExpenseDto updateFixedExpense(Long id, FixedExpenseRequest request) {
        FixedExpense expense = fixedExpense(id);
        expense.update(request.name().trim(), request.amount(), optionalCategory(request.categoryId()),
                request.dayOfMonth(), clock.instant());
        return FixedExpenseDto.from(expense);
    }

    @Override
    @Transactional
    public void deleteFixedExpense(Long id) {
        fixedExpenseRepository.delete(fixedExpense(id));
    }

    private BudgetSettings settings() {
        return settingsRepository.findById(BudgetSettings.ID)
                .orElseThrow(() -> new IllegalStateException("budget_settings row missing (V9 migration)"));
    }

    private Category optionalCategory(Long categoryId) {
        return categoryId == null ? null : spendingCategory(categoryId);
    }

    /** Income and Transfers are not spending, so they cannot hold a budget. */
    private Category spendingCategory(Long categoryId) {
        Category c = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", categoryId));
        if (!c.isCountsAsSpending()) {
            throw new BudgetException(c.getName() + " is not a spending category, so it has no budget.");
        }
        return c;
    }

    private FixedExpense fixedExpense(Long id) {
        return fixedExpenseRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Fixed expense", id));
    }

    private static BigDecimal average(BigDecimal total) {
        return total.divide(BigDecimal.valueOf(AVERAGE_MONTHS), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
