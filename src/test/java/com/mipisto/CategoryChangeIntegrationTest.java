package com.mipisto;

import com.mipisto.entity.Transaction;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.repository.AppUserRepository;
import com.mipisto.entity.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Monthly figures, and what correcting a category does to the other transactions, through the JSON API. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:categorychange;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "owner")
class CategoryChangeIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private TransactionRepository transactions;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private AppUserRepository users;

    @BeforeEach
    void user() {
        users.save(new AppUser("owner", "{noop}x", Instant.now()));
    }

    private Long add(String description, String amount, String currency, String category) {
        Transaction t = new Transaction("test", description + amount, LocalDate.of(2026, 11, 5),
                new BigDecimal(amount), currency, description, null);
        t.assignCategory(categories.findByName(category).orElseThrow());
        return transactions.save(t).getId();
    }

    private String category(Long id) {
        return transactions.findById(id).orElseThrow().getCategory().getName();
    }

    private ResultActions correct(Long id, String category) throws Exception {
        return mvc.perform(put("/api/transactions/{id}/category", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoryId\":" + categories.findByName(category).orElseThrow().getId() + "}"));
    }

    private static String shop(String prefix, String name, String town) {
        return prefix + " " + name + ", " + town + ", TARJ. :*123456";
    }

    // --- figures ---

    @Test
    void transfersAreNotIncomeAndRefundsReduceTheirCategory() throws Exception {
        add("NOMINA", "1000.00", "EUR", "Income");
        add("BIZUM DE ANA CONCEPTO CENA", "20.00", "EUR", "Transfers");
        add("ZARA", "-50.00", "EUR", "Shopping");
        add("DEVOLUCION ZARA", "15.00", "EUR", "Shopping");

        mvc.perform(get("/api/summary").param("month", "2026-11")).andExpect(status().isOk())
                .andExpect(jsonPath("$.income").value(1000.00))
                .andExpect(jsonPath("$.spent").value(35.00))
                .andExpect(jsonPath("$.net").value(965.00))
                .andExpect(jsonPath("$.byCategory[0].amount").value(35.00))
                .andExpect(jsonPath("$.trend[5].income").value(1000.00));
        mvc.perform(get("/api/transactions").param("month", "2026-11"))
                .andExpect(jsonPath("$.totalIncome").value(1000.00)).andExpect(jsonPath("$.totalSpent").value(35.00));
        mvc.perform(get("/api/budget").param("month", "2026-11")).andExpect(jsonPath("$.spent").value(35.00));
        mvc.perform(get("/api/budget").param("month", "2026-12")).andExpect(jsonPath("$.suggestedIncome").value(333.33));
    }

    @Test
    void otherCurrenciesAreShownApartAndNeverAddedToEuros() throws Exception {
        add("HOTEL", "-100.00", "USD", "Other");
        add("BAR", "-10.00", "EUR", "Food");

        mvc.perform(get("/api/summary").param("month", "2026-11"))
                .andExpect(jsonPath("$.spent").value(10.00))
                .andExpect(jsonPath("$.otherCurrencies", hasSize(1)))
                .andExpect(jsonPath("$.otherCurrencies[0].currency").value("USD"))
                .andExpect(jsonPath("$.otherCurrencies[0].spent").value(100.00));
        mvc.perform(get("/api/budget").param("month", "2026-11")).andExpect(jsonPath("$.spent").value(10.00));
    }

    // --- correcting a category ---

    @Test
    void aCorrectionFollowsTheShopHoweverItIsPaidButNotTheTown() throws Exception {
        Long paidByPhone = add(shop("PAGO MOVIL EN", "CIEN MONTADITOS", "SANTANDER ES"), "-10.00", "EUR", "Other");
        Long paidByCard = add(shop("COMPRA", "Cien Montaditos", "Madrid"), "-11.00", "EUR", "Other");
        Long refund = add(shop("DEVOLUCION COMPRA EN", "CIEN MONTADITOS", "MADRID"), "3.00", "EUR", "Income");
        Long otherShop = add(shop("PAGO MOVIL EN", "PISATASCA", "SANTANDER ES"), "-12.00", "EUR", "Other");

        correct(paidByPhone, "Food").andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction.categoryName").value("Food"))
                .andExpect(jsonPath("$.alsoChanged").value(2));

        assertThat(category(paidByCard)).isEqualTo("Food");
        assertThat(category(refund)).isEqualTo("Food");
        assertThat(category(otherShop)).isEqualTo("Other");
    }

    @Test
    void aGenericTextTeachesNothing() throws Exception {
        Long vague = add("COMPRA 4433", "-8.00", "EUR", "Other");
        Long lidl = add("COMPRA LIDL", "-9.00", "EUR", "Groceries");

        correct(vague, "Food").andExpect(status().isOk()).andExpect(jsonPath("$.ruleLearned").value(false));

        assertThat(category(vague)).isEqualTo("Food");
        assertThat(category(lidl)).isEqualTo("Groceries");
    }

    @Test
    void correctingABizumOrTransferChangesOnlyThatOne() throws Exception {
        Long rent = add("BIZUM DE ANA CONCEPTO ALQ", "300.00", "EUR", "Transfers");
        Long same = add("BIZUM DE ANA CONCEPTO ALQ", "301.00", "EUR", "Transfers");

        correct(rent, "Income").andExpect(status().isOk());

        assertThat(category(rent)).isEqualTo("Income");
        assertThat(category(same)).isEqualTo("Transfers");
    }

    @Test
    void aDescriptionWithOnlyNumbersCanBeCorrected() throws Exception {
        Long numbers = add("1234567", "-7.00", "EUR", "Other");

        correct(numbers, "Food").andExpect(status().isOk());

        assertThat(category(numbers)).isEqualTo("Food");
    }

    @Test
    void undoPutsEverythingBack() throws Exception {
        Long corrected = add(shop("PAGO MOVIL EN", "PISATASCA", "SANTANDER ES"), "-10.00", "EUR", "Other");
        Long similar = add(shop("PAGO MOVIL EN", "PISATASCA", "SANTANDER ES"), "-11.00", "EUR", "Other");
        String undoId = correct(corrected, "Food").andReturn().getResponse().getContentAsString()
                .replaceAll(".*\"undoId\":\"([^\"]+)\".*", "$1");
        assertThat(category(similar)).isEqualTo("Food");

        mvc.perform(post("/api/transactions/category-changes/{id}/undo", undoId).with(csrf())).andExpect(status().isNoContent());

        assertThat(category(corrected)).isEqualTo("Other");
        assertThat(transactions.findById(corrected).orElseThrow().isCategoryManuallySet()).isFalse();
        assertThat(category(similar)).isEqualTo("Other");
        mvc.perform(get("/api/rules")).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(post("/api/transactions/category-changes/{id}/undo", undoId).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void correctingTheSameShopAgainChangesItsRuleInsteadOfAddingAnother() throws Exception {
        Long a = add(shop("PAGO MOVIL EN", "PISATASCA", "SANTANDER ES"), "-10.00", "EUR", "Other");
        Long b = add(shop("COMPRA", "PISATASCA", "Madrid"), "-11.00", "EUR", "Other");
        Long c = add(shop("COMPRA", "PISATASCA", "Vigo"), "-12.00", "EUR", "Other");

        correct(a, "Food");
        correct(b, "Entertainment");

        assertThat(category(c)).isEqualTo("Entertainment");
        mvc.perform(get("/api/rules")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].text").value("PISATASCA"))
                .andExpect(jsonPath("$[0].categoryName").value("Entertainment"));
    }

    @Test
    void deletingARuleGivesBackTheDefaultCategory() throws Exception {
        Long zara = add(shop("PAGO MOVIL EN", "ZARA", "SANTANDER ES"), "-10.00", "EUR", "Shopping");
        Long other = add(shop("PAGO MOVIL EN", "ZARA", "SANTANDER ES"), "-11.00", "EUR", "Shopping");
        correct(zara, "Food");
        assertThat(category(other)).isEqualTo("Food");
        String id = mvc.perform(get("/api/rules")).andExpect(jsonPath("$", hasSize(1)))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"id\":(\\d+).*", "$1");

        mvc.perform(delete("/api/rules/{id}", id).with(csrf())).andExpect(status().isNoContent());

        assertThat(category(other)).isEqualTo("Shopping");
        assertThat(category(zara)).as("chosen by hand").isEqualTo("Food");
        mvc.perform(get("/api/rules")).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(delete("/api/rules/{id}", id).with(csrf())).andExpect(status().isNotFound());
    }
}
