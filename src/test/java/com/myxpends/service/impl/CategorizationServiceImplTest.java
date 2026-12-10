package com.myxpends.service.impl;

import com.myxpends.entity.Category;
import com.myxpends.entity.CategoryRule;
import com.myxpends.entity.RuleSource;
import com.myxpends.repository.CategoryRepository;
import com.myxpends.repository.CategoryRuleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CategorizationServiceImplTest {

    private static final BigDecimal SPENT = new BigDecimal("-10.00");

    private final Category groceries = new Category("Groceries", "#000000", true);
    private final Category food = new Category("Food", "#000000", true);
    private final Category transport = new Category("Transport", "#000000", true);
    private final Category shopping = new Category("Shopping", "#000000", true);
    private final Category subscriptions = new Category("Subscriptions", "#000000", true);
    private final Category other = new Category("Other", "#000000", true);
    private final Category income = new Category("Income", "#000000", false);

    private final List<CategoryRule> rules = new ArrayList<>();

    @Mock
    private CategoryRuleRepository ruleRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @InjectMocks
    private CategorizationServiceImpl service;

    @BeforeEach
    void setUp() {
        rules.add(new CategoryRule("MERCADONA", groceries, RuleSource.SYSTEM));
        rules.add(new CategoryRule("UBER", transport, RuleSource.SYSTEM));
        rules.add(new CategoryRule("UBER EATS", food, RuleSource.SYSTEM));
        rules.add(new CategoryRule("AMAZON", shopping, RuleSource.SYSTEM));
        rules.add(new CategoryRule("AMAZON PRIME", subscriptions, RuleSource.SYSTEM));
        rules.add(new CategoryRule("BP", transport, RuleSource.SYSTEM));
        when(ruleRepository.findAllWithCategory()).thenReturn(rules);
        when(categoryRepository.findByName("Other")).thenReturn(Optional.of(other));
        when(categoryRepository.findByName("Income")).thenReturn(Optional.of(income));
    }

    @Test
    void matchesKeywordIgnoringCaseAccentsAndCardNumbers() {
        assertThat(service.categorize("Compra tarj. 5402XXXX1234 Mercadona Valencia", null, SPENT))
                .isSameAs(groceries);
    }

    @Test
    void longerKeywordWins() {
        assertThat(service.categorize("UBER EATS ORDER", null, SPENT)).isSameAs(food);
        assertThat(service.categorize("UBER TRIP", null, SPENT)).isSameAs(transport);
        assertThat(service.categorize("AMAZON PRIME RENEWAL", null, SPENT)).isSameAs(subscriptions);
        assertThat(service.categorize("AMAZON EU SARL", null, SPENT)).isSameAs(shopping);
    }

    @Test
    void matchesWholeWordsOnly() {
        assertThat(service.categorize("BPAY SERVICES", null, SPENT)).isSameAs(other);
        assertThat(service.categorize("BP OIL ESPANA", null, SPENT)).isSameAs(transport);
    }

    @Test
    void usesMerchantWhenPresent() {
        assertThat(service.categorize("PAGO TARJETA", "Mercadona", SPENT)).isSameAs(groceries);
    }

    @Test
    void fallsBackToOtherForExpensesAndIncomeForMoneyReceived() {
        assertThat(service.categorize("BAR LA ESQUINA", null, SPENT)).isSameAs(other);
        assertThat(service.categorize("SOMETHING UNKNOWN", null, new BigDecimal("50.00"))).isSameAs(income);
    }

    @Test
    void userRuleBeatsLongerSystemRule() {
        rules.add(new CategoryRule("UBER", food, RuleSource.USER));
        assertThat(service.categorize("UBER EATS ORDER", null, SPENT)).isSameAs(food);
        assertThat(service.categorize("UBER TRIP", null, SPENT)).isSameAs(food);
    }

    @Test
    void learnCreatesUserRuleFromMerchant() {
        when(ruleRepository.findByKeyword("BAR LA ESQUINA")).thenReturn(Optional.empty());

        String keyword = service.learnFromCorrection("PAGO 1234 XYZ", "Bar La Esquina", food);

        assertThat(keyword).isEqualTo("BAR LA ESQUINA");
        ArgumentCaptor<CategoryRule> saved = ArgumentCaptor.forClass(CategoryRule.class);
        verify(ruleRepository).save(saved.capture());
        assertThat(saved.getValue().getCategory()).isSameAs(food);
        assertThat(saved.getValue().getSource()).isEqualTo(RuleSource.USER);
    }

    @Test
    void learnUsesDescriptionWithoutDigitsWhenNoMerchant() {
        when(ruleRepository.findByKeyword(any())).thenReturn(Optional.empty());

        String keyword = service.learnFromCorrection("Café Plaza 0045 Madrid", null, food);

        assertThat(keyword).isEqualTo("CAFE PLAZA MADRID");
        assertThat(service.categorize("CAFE PLAZA 9999 MADRID", null, SPENT)).isNotNull();
    }

    @Test
    void learnOverwritesExistingRule() {
        CategoryRule existing = new CategoryRule("AMAZON", shopping, RuleSource.SYSTEM);
        when(ruleRepository.findByKeyword("AMAZON")).thenReturn(Optional.of(existing));

        service.learnFromCorrection("AMAZON EU SARL", "Amazon", groceries);

        assertThat(existing.getCategory()).isSameAs(groceries);
        assertThat(existing.getSource()).isEqualTo(RuleSource.USER);
    }

    @Test
    void newRulesApplyAfterLearning() {
        assertThat(service.categorize("BAR LA ESQUINA", null, SPENT)).isSameAs(other);
        when(ruleRepository.findByKeyword(any())).thenReturn(Optional.empty());
        service.learnFromCorrection("BAR LA ESQUINA", null, food);
        rules.add(new CategoryRule("BAR LA ESQUINA", food, RuleSource.USER)); // what the repository now returns

        assertThat(service.categorize("BAR LA ESQUINA", null, SPENT)).isSameAs(food);
    }
}
