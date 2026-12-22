package com.mipisto.service.impl;

import com.mipisto.dto.MonthSummaryDto.CategoryTotal;
import com.mipisto.dto.MonthSummaryDto.CurrencyTotals;
import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryType;
import com.mipisto.entity.Transaction;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one place that decides what counts as spent and as income, for the overview, the transactions and
 * the budget. Refunds reduce the spending of their category, ignored categories count as neither, and
 * currencies are never added together.
 *
 * @param byCategory net spending per category, largest first; negative when more was refunded than spent
 */
record MonthlyTotals(BigDecimal spent, BigDecimal income, List<CategoryTotal> byCategory) {

    static final String MAIN_CURRENCY = "EUR";

    /** Totals of the euro transactions. */
    static MonthlyTotals of(Collection<Transaction> transactions) {
        return of(transactions, MAIN_CURRENCY);
    }

    /** Totals of every other currency present. */
    static List<CurrencyTotals> otherCurrencies(Collection<Transaction> transactions) {
        return transactions.stream().map(Transaction::getCurrency).distinct()
                .filter(currency -> !MAIN_CURRENCY.equals(currency)).sorted()
                .map(currency -> {
                    MonthlyTotals totals = of(transactions, currency);
                    return new CurrencyTotals(currency, totals.spent(), totals.income());
                })
                .filter(t -> t.spent().signum() != 0 || t.income().signum() != 0)
                .toList();
    }

    private static MonthlyTotals of(Collection<Transaction> transactions, String currency) {
        BigDecimal spent = BigDecimal.ZERO;
        BigDecimal income = BigDecimal.ZERO;
        Map<Long, CategoryTotal> perCategory = new LinkedHashMap<>();
        for (Transaction t : transactions) {
            if (!currency.equals(t.getCurrency())) {
                continue;
            }
            switch (typeOf(t)) {
                case INCOME -> income = income.add(t.getAmount());
                case SPENDING -> {
                    BigDecimal out = t.getAmount().negate();
                    spent = spent.add(out);
                    Category c = t.getCategory();
                    CategoryTotal total = c == null
                            ? new CategoryTotal(null, "Uncategorized", "#9E9E9E", out)
                            : new CategoryTotal(c.getId(), c.getName(), c.getColor(), out);
                    perCategory.merge(total.categoryId(), total, (a, b) ->
                            new CategoryTotal(a.categoryId(), a.name(), a.color(), a.amount().add(b.amount())));
                }
                case IGNORED -> { }
            }
        }
        return new MonthlyTotals(spent, income, perCategory.values().stream()
                .filter(c -> c.amount().signum() != 0)
                .sorted(Comparator.comparing(CategoryTotal::amount).reversed())
                .toList());
    }

    private static CategoryType typeOf(Transaction t) {
        if (t.getCategory() != null) {
            return t.getCategory().getType();
        }
        return t.getAmount().signum() > 0 ? CategoryType.INCOME : CategoryType.SPENDING;
    }
}
