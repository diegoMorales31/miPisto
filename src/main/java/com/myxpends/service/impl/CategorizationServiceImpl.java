package com.myxpends.service.impl;

import com.myxpends.entity.Category;
import com.myxpends.entity.CategoryRule;
import com.myxpends.entity.RuleSource;
import com.myxpends.repository.CategoryRepository;
import com.myxpends.repository.CategoryRuleRepository;
import com.myxpends.service.CategorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CategorizationServiceImpl implements CategorizationService {

    static final String INCOME = "Income";
    static final String OTHER = "Other";
    private static final int MAX_KEYWORD_LENGTH = 100;

    private record CompiledRule(Pattern pattern, Category category) {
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
        String text = normalize((merchant == null ? "" : merchant) + " " + description);
        for (CompiledRule rule : rules()) {
            if (rule.pattern().matcher(text).find()) {
                return rule.category();
            }
        }
        String fallback = amount.signum() > 0 ? INCOME : OTHER;
        return categoryRepository.findByName(fallback)
                .orElseThrow(() -> new IllegalStateException("Missing default category " + fallback));
    }

    @Override
    @Transactional
    public String learnFromCorrection(String description, String merchant, Category category) {
        String keyword = normalize(merchant);
        if (keyword.isEmpty()) {
            keyword = normalize(description);
        }
        if (keyword.isEmpty()) {
            throw new IllegalArgumentException("Nothing to learn from: description and merchant are empty");
        }
        if (keyword.length() > MAX_KEYWORD_LENGTH) {
            keyword = keyword.substring(0, MAX_KEYWORD_LENGTH).trim();
        }
        String finalKeyword = keyword;
        ruleRepository.findByKeyword(keyword).ifPresentOrElse(
                rule -> rule.reassign(category, RuleSource.USER),
                () -> ruleRepository.save(new CategoryRule(finalKeyword, category, RuleSource.USER)));
        cachedRules = null;
        return keyword;
    }

    /**
     * Upper case, no accents, and without tokens containing digits (card numbers, dates, references),
     * so "Compra tarj. 5402XXXX1234 Mercadona" and "COMPRA TARJ. 9999XXXX0000 MERCADONA" look the same.
     * Rules are stored and matched in this form.
     */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String noAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return Arrays.stream(noAccents.toUpperCase(Locale.ROOT).split("\\s+"))
                .filter(token -> !token.isEmpty() && token.chars().noneMatch(Character::isDigit))
                .collect(Collectors.joining(" "));
    }

    private List<CompiledRule> rules() {
        List<CompiledRule> rules = cachedRules;
        if (rules == null) {
            rules = ruleRepository.findAllWithCategory().stream()
                    .sorted(Comparator
                            .comparing((CategoryRule r) -> r.getSource() == RuleSource.USER ? 0 : 1)
                            .thenComparing(r -> -r.getKeyword().length()))
                    .map(r -> new CompiledRule(wholeWords(r.getKeyword()), r.getCategory()))
                    .toList();
            cachedRules = rules;
        }
        return rules;
    }

    /** Matches the keyword only as whole words: "BP" matches "BP OIL" but not "BPAY". */
    private static Pattern wholeWords(String keyword) {
        return Pattern.compile("(?<![A-Z0-9])" + Pattern.quote(keyword) + "(?![A-Z0-9])");
    }
}
