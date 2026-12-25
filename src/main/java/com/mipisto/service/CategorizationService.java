package com.mipisto.service;

import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryRule;

import java.math.BigDecimal;
import java.util.Optional;

public interface CategorizationService {

    /**
     * Picks a category from the rules. A rule for exactly this shop wins, then the longest keyword; between
     * equal ones, yours. With no match: "Income" for money received, "Other" for money spent and for
     * refunds of a purchase. A Bizum or transfer received is never matched by the shops its text mentions.
     */
    Category categorize(String description, String merchant, BigDecimal amount);

    /**
     * Turns a manual correction into a USER rule (creating or changing it), so the same shop gets the same
     * category from now on. Empty when there is nothing to learn: a Bizum or transfer, or a text with only
     * generic words or numbers.
     */
    Optional<LearnedRule> learnFromCorrection(String description, String merchant, Category category);

    /** Whether the rule applies to this text, even if a more specific one wins. */
    boolean matches(CategoryRule rule, String description, String merchant);

    /** Takes back what a correction taught, unless the rule has changed again since. */
    void forget(LearnedRule learned);

    /** Deletes a rule of yours; a built-in one that you had changed goes back to its original category. */
    void delete(CategoryRule rule);

    /** @param previousCategory what the rule said before, null if the rule is new */
    record LearnedRule(CategoryRule rule, Category learnedCategory, Category previousCategory, boolean wasYours) {
    }
}
