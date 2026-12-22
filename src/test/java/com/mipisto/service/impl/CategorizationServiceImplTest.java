package com.mipisto.service.impl;

import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryType;
import com.mipisto.entity.CategoryRule;
import com.mipisto.entity.RuleSource;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.CategoryRuleRepository;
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

    private final Category groceries = new Category("Groceries", "#000000", CategoryType.SPENDING);
    private final Category food = new Category("Food", "#000000", CategoryType.SPENDING);
    private final Category transport = new Category("Transport", "#000000", CategoryType.SPENDING);
    private final Category shopping = new Category("Shopping", "#000000", CategoryType.SPENDING);
    private final Category subscriptions = new Category("Subscriptions", "#000000", CategoryType.SPENDING);
    private final Category other = new Category("Other", "#000000", CategoryType.SPENDING);
    private final Category income = new Category("Income", "#000000", CategoryType.INCOME);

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
    void moreSpecificBuiltInRuleBeatsAShorterLearnedOneAndYoursWinsATie() {
        rules.add(new CategoryRule("UBER", shopping, RuleSource.USER));
        assertThat(service.categorize("UBER EATS ORDER", null, SPENT)).isSameAs(food);
        assertThat(service.categorize("UBER TRIP", null, SPENT)).isSameAs(shopping);
    }

    @Test
    void aLearnedShopMatchesOnlyThatShopNeverTheTown() {
        rules.add(new CategoryRule("SANTANDER", shopping, RuleSource.USER)); // from "PAGO MOVIL EN 1234 SANTANDER, …"
        assertThat(service.categorize("PAGO MOVIL EN 1234 SANTANDER, SANTANDER ES, TARJ. :*123456", null, SPENT)).isSameAs(shopping);
        assertThat(service.categorize("PAGO MOVIL EN PISATASCA, SANTANDER ES, TARJ. :*123456", null, SPENT)).isSameAs(other);
        assertThat(service.categorize("COMPRA MERCADONA SANTANDER, SANTANDER, TARJETA 1234 , COMISION 0,00", null, SPENT)).isSameAs(groceries);
    }

    @Test
    void rulesLearnedBeforeShopNamesKeepWorking() {
        rules.add(new CategoryRule("PAGO MOVIL EN DONDE PELI, GALIZANO ES, TARJ.", food, RuleSource.USER));
        assertThat(service.categorize("PAGO MOVIL EN DONDE PELI, GALIZANO ES, TARJ. :*123456", null, SPENT)).isSameAs(food);
    }

    @Test
    void aTransferReceivedIgnoresTheShopsItMentionsButASalaryIsIncome() {
        BigDecimal received = new BigDecimal("20.00");
        Category transfers = new Category("Transfers", "#000000", CategoryType.IGNORED);
        rules.add(new CategoryRule("BIZUM", transfers, RuleSource.SYSTEM));
        rules.add(new CategoryRule("TRANSFERENCIA", transfers, RuleSource.SYSTEM));
        rules.add(new CategoryRule("NOMINA", income, RuleSource.SYSTEM));
        assertThat(service.categorize("BIZUM DE ANA CONCEPTO MERCADONA", null, received)).isSameAs(transfers);
        assertThat(service.categorize("TRANSFERENCIA DE ACME CONCEPTO NOMINA", null, received)).isSameAs(income);
    }

    @Test
    void aPurchaseRefundIsNeverIncome() {
        BigDecimal received = new BigDecimal("20.00");
        assertThat(service.categorize("DEVOLUCION COMPRA EN NEWYORKER, MADRID, TARJETA 1234", null, received)).isSameAs(other);
        assertThat(service.categorize("DEVOLUCION COMPRA EN AMAZON, MADRID, TARJETA 1234", null, received)).isSameAs(shopping);
    }

    @Test
    void correctingWhatAMoreSpecificRuleSortedChangesThatRule() {
        CategoryRule prime = rules.get(4);
        when(ruleRepository.findByKeyword("AMAZON PRIME")).thenReturn(Optional.of(prime));

        service.learnFromCorrection("AMAZON PRIME RENEWAL", "Amazon", food);

        assertThat(prime.getCategory()).isSameAs(food);
        assertThat(service.categorize("AMAZON PRIME RENEWAL", "Amazon", SPENT)).isSameAs(food);
        assertThat(service.categorize("AMAZON EU SARL", "Amazon", SPENT)).isSameAs(shopping);
        service.delete(prime);
        assertThat(prime.getCategory()).as("back to the built-in category").isSameAs(subscriptions);
    }

    @Test
    void learnCreatesUserRuleFromMerchant() {
        when(ruleRepository.findByKeyword("BAR LA ESQUINA")).thenReturn(Optional.empty());

        String keyword = service.learnFromCorrection("PAGO 1234 XYZ", "Bar La Esquina", food).orElseThrow().rule().getKeyword();

        assertThat(keyword).isEqualTo("BAR LA ESQUINA");
        ArgumentCaptor<CategoryRule> saved = ArgumentCaptor.forClass(CategoryRule.class);
        verify(ruleRepository).save(saved.capture());
        assertThat(saved.getValue().getCategory()).isSameAs(food);
        assertThat(saved.getValue().getSource()).isEqualTo(RuleSource.USER);
    }

    @Test
    void learnUsesDescriptionWithoutDigitsWhenNoMerchant() {
        when(ruleRepository.findByKeyword(any())).thenReturn(Optional.empty());

        String keyword = service.learnFromCorrection("Café Plaza 0045 Madrid", null, food).orElseThrow().rule().getKeyword();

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
