package com.mipisto.service.impl;

import com.mipisto.dto.CategoryBudgetDto;
import com.mipisto.dto.CategoryBudgetDto.Status;
import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class BudgetServiceImplTest {

    private static final Category FOOD = new Category("Food", "#000000", CategoryType.SPENDING);

    private static CategoryBudgetDto category(String limit, String fixed, String spent) {
        return BudgetServiceImpl.category(FOOD, limit == null ? null : new BigDecimal(limit),
                fixed == null ? null : new BigDecimal(fixed), new BigDecimal(spent), BigDecimal.ZERO);
    }

    @Test
    void thePlanIsTheFixedExpensesPlusTheLimit() {
        CategoryBudgetDto housing = category("100", "600", "650");

        assertThat(housing.planned()).isEqualByComparingTo("700");
        assertThat(housing.percent()).isEqualTo(92);
        assertThat(housing.status()).isEqualTo(Status.WARNING);
    }

    @Test
    void onlyFixedExpensesStillMakeAPlan() {
        CategoryBudgetDto subscriptions = category(null, "15.99", "0");

        assertThat(subscriptions.planned()).isEqualByComparingTo("15.99");
        assertThat(subscriptions.limit()).isNull();
        assertThat(subscriptions.status()).isEqualTo(Status.OK);
    }

    @Test
    void statusFollowsHowMuchOfThePlanIsSpent() {
        assertThat(category("100", null, "79.99").status()).isEqualTo(Status.OK);
        assertThat(category("100", null, "80").status()).isEqualTo(Status.WARNING);
        assertThat(category("100", null, "100").status()).isEqualTo(Status.WARNING);
        assertThat(category("100", null, "100.01").status()).isEqualTo(Status.OVER);
        assertThat(category("100", null, "250").percent()).isEqualTo(250);
    }

    @Test
    void withoutLimitOrFixedExpensesThereIsNoBudget() {
        CategoryBudgetDto food = category(null, null, "40");

        assertThat(food.planned()).isNull();
        assertThat(food.percent()).isNull();
        assertThat(food.status()).isEqualTo(Status.NO_BUDGET);
    }

    @Test
    void aZeroLimitIsOverWithTheFirstEuroSpent() {
        assertThat(category("0", null, "0").status()).isEqualTo(Status.OK);
        assertThat(category("0", null, "0.01").status()).isEqualTo(Status.OVER);
        assertThat(category("0", null, "0.01").percent()).isNull();
    }

    @Test
    void moreRefundedThanSpentIsNothingUsedRatherThanANegativePercent() {
        assertThat(category("100", null, "-20").percent()).isZero();
        assertThat(category("100", null, "-20").status()).isEqualTo(Status.OK);
    }
}
