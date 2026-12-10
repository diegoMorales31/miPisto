package com.myxpends.service;

import com.myxpends.entity.Category;

import java.math.BigDecimal;

public interface CategorizationService {

    /**
     * Picks a category from the rules. User rules win over system rules, longer keywords over shorter ones.
     * With no match: "Income" for money received, "Other" for money spent.
     */
    Category categorize(String description, String merchant, BigDecimal amount);

    /**
     * Turns a manual correction into a USER rule (creating or overwriting it) so similar
     * transactions get the same category in the future.
     *
     * @return the keyword of the rule
     */
    String learnFromCorrection(String description, String merchant, Category category);
}
