package com.mipisto.service.impl;

import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryRule;
import com.mipisto.entity.CategoryType;
import com.mipisto.entity.RuleSource;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.CategoryRuleRepository;
import com.mipisto.service.CategorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class CategorizationServiceImpl implements CategorizationService {

    static final String INCOME = "Income";
    static final String OTHER = "Other";
    private static final int MAX_KEYWORD_LENGTH = 100;

    private record CompiledRule(String keyword, Pattern pattern, Category category, boolean yours, boolean builtIn) {

        static CompiledRule of(CategoryRule r) {
            // Whole words only: "BP" matches "BP OIL" but not "BPAY".
            Pattern words = Pattern.compile("(?<![A-Z0-9])" + Pattern.quote(r.getKeyword()) + "(?![A-Z0-9])");
            return new CompiledRule(r.getKeyword(), words, r.getCategory(), r.getSource() == RuleSource.USER, r.isBuiltIn());
        }

        /**
         * A shop you taught must be the shop itself. Looked for in the whole text, a shop called
         * "SANTANDER" would match every payment made in that town.
         */
        boolean matches(TransactionText text) {
            boolean shopOnly = yours && !builtIn && text.shop() != null && !TransactionText.isWholePaymentText(keyword);
            return shopOnly ? isShopOf(text) : pattern.matcher(text.full()).find();
        }

        boolean isShopOf(TransactionText text) {
            return yours && keyword.equals(text.shop());
        }
    }

    private final CategoryRuleRepository ruleRepository;
    private final CategoryRepository categoryRepository;

    /** Rules ordered by priority; reloaded after a rule changes. */
    private volatile List<CompiledRule> cachedRules;

    public CategorizationServiceImpl(CategoryRuleRepository ruleRepository, CategoryRepository categoryRepository) {
        this.ruleRepository = ruleRepository;
        this.categoryRepository = categoryRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Category categorize(String description, String merchant, BigDecimal amount) {
        TransactionText text = TransactionText.of(description, merchant);
        boolean received = amount.signum() > 0;
        List<CompiledRule> matching = rules().stream().filter(r -> r.matches(text)).toList();
        if (received && text.isTransfer()) {
            // "BIZUM DE ANA CONCEPTO CINE" is not a cinema refund, but a transfer with "NOMINA" is a salary.
            Optional<CompiledRule> income = matching.stream()
                    .filter(r -> r.category().getType() == CategoryType.INCOME).findFirst();
            matching = income.map(List::of).orElse(matching.stream()
                    .filter(r -> new TransactionText(r.keyword(), null).isTransfer()).toList());
        }
        return matching.stream().filter(r -> r.isShopOf(text)).findFirst()
                .or(matching.stream()::findFirst)
                .map(CompiledRule::category)
                .orElseGet(() -> named(received && !text.isPurchaseRefund() ? INCOME : OTHER));
    }

    private Category named(String name) {
        return categoryRepository.findByName(name)
                .orElseThrow(() -> new IllegalStateException("Missing default category " + name));
    }

    @Override
    @Transactional
    public Optional<LearnedRule> learnFromCorrection(String description, String merchant, Category category) {
        TransactionText text = TransactionText.of(description, merchant);
        String keyword = keywordFor(text, merchant);
        if (keyword == null) {
            return Optional.empty();
        }
        LearnedRule learned = ruleRepository.findByKeyword(keyword)
                .map(rule -> {
                    LearnedRule change = new LearnedRule(rule, category, rule.getCategory(), rule.getSource() == RuleSource.USER);
                    rule.reassign(category, RuleSource.USER);
                    return change;
                })
                .orElseGet(() -> {
                    CategoryRule rule = new CategoryRule(keyword, category, RuleSource.USER);
                    ruleRepository.save(rule);
                    return new LearnedRule(rule, category, null, false);
                });
        rulesChanged();
        return Optional.of(learned);
    }

    private String keywordFor(TransactionText text, String merchant) {
        if (text.isTransfer() && text.shop() == null) {
            return null;
        }
        if (text.shop() != null) {
            return shorten(text.shop());
        }
        String fromMerchant = TransactionText.normalize(merchant);
        String keyword = shorten(fromMerchant.isEmpty() ? text.full() : fromMerchant);
        if (TransactionText.isGeneric(keyword)) {
            return null;
        }
        // A more specific rule ("AMAZON PRIME") would keep winning over this one ("AMAZON"), so it is the one to change.
        return rules().stream().filter(r -> r.keyword().length() > keyword.length() && r.matches(text))
                .map(CompiledRule::keyword).findFirst().orElse(keyword);
    }

    private static String shorten(String keyword) {
        if (keyword.length() <= MAX_KEYWORD_LENGTH) {
            return keyword;
        }
        int end = keyword.lastIndexOf(' ', MAX_KEYWORD_LENGTH);
        return keyword.substring(0, end > 0 ? end : MAX_KEYWORD_LENGTH);
    }

    @Override
    public boolean matches(CategoryRule rule, String description, String merchant) {
        return CompiledRule.of(rule).matches(TransactionText.of(description, merchant));
    }

    @Override
    @Transactional
    public void forget(LearnedRule learned) {
        ruleRepository.findByKeyword(learned.rule().getKeyword())
                .filter(rule -> rule.getSource() == RuleSource.USER
                        && rule.getCategory().getId().equals(learned.learnedCategory().getId()))
                .ifPresent(rule -> {
                    if (learned.previousCategory() == null) {
                        ruleRepository.delete(rule);
                    } else {
                        rule.reassign(categoryRepository.getReferenceById(learned.previousCategory().getId()),
                                learned.wasYours() ? RuleSource.USER : RuleSource.SYSTEM);
                    }
                });
        rulesChanged();
    }

    @Override
    @Transactional
    public void delete(CategoryRule rule) {
        if (rule.isBuiltIn()) {
            rule.restoreDefault();
        } else {
            ruleRepository.delete(rule);
        }
        rulesChanged();
    }

    /** Reloads now, for this change, and once it is committed or undone, for everybody else. */
    private void rulesChanged() {
        cachedRules = null;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    cachedRules = null;
                }
            });
        }
    }

    private List<CompiledRule> rules() {
        List<CompiledRule> rules = cachedRules;
        if (rules == null) {
            rules = ruleRepository.findAllWithCategory().stream()
                    .map(CompiledRule::of)
                    .sorted(Comparator.comparing((CompiledRule r) -> -r.keyword().length())
                            .thenComparing(r -> !r.yours()))
                    .toList();
            cachedRules = rules;
        }
        return rules;
    }
}
