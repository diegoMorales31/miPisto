package com.mipisto.service.impl;

import com.mipisto.dto.CategoryChangeDto;
import com.mipisto.dto.MonthTransactionsDto;
import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryType;
import com.mipisto.entity.CategoryRule;
import com.mipisto.entity.RuleSource;
import com.mipisto.entity.Transaction;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.CategorizationService;
import com.mipisto.service.CategorizationService.LearnedRule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionServiceImplTest {

    private final Category food = new Category("Food", "#000000", CategoryType.SPENDING);
    private final Category other = new Category("Other", "#000000", CategoryType.SPENDING);
    private final Category income = new Category("Income", "#000000", CategoryType.INCOME);
    private final Category transfers = new Category("Transfers", "#000000", CategoryType.IGNORED);

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private CategorizationService categorizationService;
    @InjectMocks
    private TransactionServiceImpl service;

    private static Transaction tx(String description, String amount, Category category) {
        Transaction t = new Transaction("demo", description, LocalDate.of(2026, 11, 3),
                new BigDecimal(amount), "EUR", description, null);
        t.assignCategory(category);
        return t;
    }

    @Test
    void monthTotalsCountOnlySpendingCategories() {
        YearMonth month = YearMonth.of(2026, 11);
        when(transactionRepository.findByBookingDateBetweenOrderByBookingDateDescIdDesc(
                month.atDay(1), month.atEndOfMonth()))
                .thenReturn(List.of(
                        tx("BAR", "-16.00", food),
                        tx("THING", "-4.50", other),
                        tx("TO SAVINGS", "-300.00", transfers),
                        tx("SALARY", "2100.00", income)));

        MonthTransactionsDto result = service.findByMonth(month);

        assertThat(result.transactions()).hasSize(4);
        assertThat(result.totalSpent()).isEqualByComparingTo("20.50");
        assertThat(result.totalIncome()).isEqualByComparingTo("2100.00");
    }

    @Test
    void updateCategoryMarksManualLearnsAndRecategorizesAutomaticOnes() {
        Transaction corrected = tx("BAR LA ESQUINA", "-16.00", other);
        Transaction automatic = tx("BAR LA ESQUINA", "-9.00", other);
        when(transactionRepository.findById(1L)).thenReturn(Optional.of(corrected));
        when(categoryRepository.findById(2L)).thenReturn(Optional.of(food));
        when(transactionRepository.findByCategoryManuallySetFalse()).thenReturn(List.of(automatic));
        CategoryRule rule = new CategoryRule("BAR LA ESQUINA", food, RuleSource.USER);
        when(categorizationService.learnFromCorrection("BAR LA ESQUINA", null, food))
                .thenReturn(Optional.of(new LearnedRule(rule, food, null, false)));
        when(categorizationService.matches(rule, "BAR LA ESQUINA", null)).thenReturn(true);
        when(categorizationService.categorize(any(), any(), any())).thenReturn(food);

        CategoryChangeDto change = service.updateCategory(1L, 2L);

        assertThat(change.alsoChanged()).isEqualTo(1);
        assertThat(corrected.getCategory()).isSameAs(food);
        assertThat(corrected.isCategoryManuallySet()).isTrue();
        assertThat(automatic.getCategory()).isSameAs(food);
        assertThat(automatic.isCategoryManuallySet()).isFalse();
    }

    @Test
    void updateCategoryFailsForUnknownTransaction() {
        when(transactionRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateCategory(99L, 2L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Transaction 99");
    }
}
