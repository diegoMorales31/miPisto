package com.mipisto;

import com.mipisto.entity.AppUser;
import com.mipisto.entity.Category;
import com.mipisto.entity.Transaction;
import com.mipisto.repository.AppUserRepository;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "My budget" through the JSON API, against the real Spring setup and an in-memory database. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:budgettest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "owner")
class BudgetApiIntegrationTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AppUserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private CategoryRepository categoryRepository;

    private Long housing;
    private Long food;
    private Long income;

    @BeforeEach
    void seed() {
        userRepository.save(new AppUser("owner", passwordEncoder.encode("the owner password"), Instant.now()));
        housing = categoryRepository.findByName("Housing").orElseThrow().getId();
        food = categoryRepository.findByName("Food").orElseThrow().getId();
        income = categoryRepository.findByName("Income").orElseThrow().getId();
        // Three months before December: 1500 + 1500 + 1800 income, 90 + 60 + 0 on food.
        add("s1", "2026-09-28", "1500.00", "Income");
        add("s2", "2026-10-28", "1500.00", "Income");
        add("s3", "2026-11-28", "1800.00", "Income");
        add("f1", "2026-09-10", "-90.00", "Food");
        add("f2", "2026-10-10", "-60.00", "Food");
        // December: rent arrives from the bank, some food, and money moved to savings (not spending).
        add("r1", "2026-12-01", "-600.00", "Housing");
        add("f3", "2026-12-05", "-85.00", "Food");
        add("t1", "2026-12-06", "-300.00", "Transfers");
    }

    private void add(String id, String date, String amount, String category) {
        Transaction t = new Transaction("test", id, LocalDate.parse(date), new BigDecimal(amount), "EUR", id, null);
        Category c = categoryRepository.findByName(category).orElseThrow();
        t.assignCategory(c);
        transactionRepository.save(t);
    }

    private ResultActions put(String url, String json) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions december() throws Exception {
        return mvc.perform(get("/api/budget").param("month", "2026-12"));
    }

    @Test
    void anEmptyBudgetSuggestsFromTheThreeMonthsBefore() throws Exception {
        december()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expectedIncome").doesNotExist())
                .andExpect(jsonPath("$.suggestedIncome").value(1600.00))
                .andExpect(jsonPath("$.unassigned").doesNotExist())
                .andExpect(jsonPath("$.spent").value(685.00))
                .andExpect(jsonPath("$.categories[?(@.name == 'Food')].averageSpent").value(50.00))
                .andExpect(jsonPath("$.categories[?(@.name == 'Food')].status").value("NO_BUDGET"))
                .andExpect(jsonPath("$.categories[*].name", not(hasItem("Income"))))
                .andExpect(jsonPath("$.categories[*].name", not(hasItem("Transfers"))));
    }

    @Test
    void fixedExpensesAndLimitsMakeThePlanWithoutCountingRentTwice() throws Exception {
        put("/api/budget/income", "{\"amount\": 1800}").andExpect(status().isNoContent());
        mvc.perform(post("/api/budget/fixed-expenses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \" Rent \", \"amount\": 600, \"categoryId\": " + housing + ", \"dayOfMonth\": 1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Rent"))
                .andExpect(jsonPath("$.categoryName").value("Housing"));
        mvc.perform(post("/api/budget/fixed-expenses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Gym\", \"amount\": 35}"))
                .andExpect(status().isCreated());
        put("/api/budget/categories/" + food, "{\"amount\": 100}").andExpect(status().isNoContent());

        december()
                .andExpect(jsonPath("$.expectedIncome").value(1800.00))
                .andExpect(jsonPath("$.fixedTotal").value(635.00))
                .andExpect(jsonPath("$.limitsTotal").value(100.00))
                .andExpect(jsonPath("$.planned").value(735.00))
                .andExpect(jsonPath("$.unassigned").value(1065.00))
                .andExpect(jsonPath("$.fixedExpenses[0].name").value("Rent"))
                .andExpect(jsonPath("$.categories[0].name").value("Housing"))
                .andExpect(jsonPath("$.categories[0].planned").value(600.00))
                .andExpect(jsonPath("$.categories[0].spent").value(600.00))
                .andExpect(jsonPath("$.categories[0].status").value("WARNING"))
                .andExpect(jsonPath("$.categories[1].name").value("Food"))
                .andExpect(jsonPath("$.categories[1].percent").value(85))
                .andExpect(jsonPath("$.categories[1].status").value("WARNING"));
    }

    @Test
    void clearingAValueRemovesIt() throws Exception {
        put("/api/budget/income", "{\"amount\": 1800}");
        put("/api/budget/categories/" + food, "{\"amount\": 100}");
        put("/api/budget/income", "{\"amount\": null}").andExpect(status().isNoContent());
        put("/api/budget/categories/" + food, "{\"amount\": null}").andExpect(status().isNoContent());

        december()
                .andExpect(jsonPath("$.expectedIncome").doesNotExist())
                .andExpect(jsonPath("$.limitsTotal").value(0))
                .andExpect(jsonPath("$.categories[?(@.name == 'Food')].status").value("NO_BUDGET"));
    }

    @Test
    void aFixedExpenseCanBeEditedAndDeleted() throws Exception {
        String body = mvc.perform(post("/api/budget/fixed-expenses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Netflix\", \"amount\": 12.99}"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1"));

        put("/api/budget/fixed-expenses/" + id, "{\"name\": \"Netflix\", \"amount\": 15.99, \"dayOfMonth\": 20}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(15.99))
                .andExpect(jsonPath("$.dayOfMonth").value(20));
        mvc.perform(delete("/api/budget/fixed-expenses/" + id).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/budget/fixed-expenses/" + id).with(csrf())).andExpect(status().isNotFound());
        december().andExpect(jsonPath("$.fixedTotal").value(0));
    }

    @Test
    void incomeAndTransfersCannotHoldABudget() throws Exception {
        put("/api/budget/categories/" + income, "{\"amount\": 100}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Income is not a spending category, so it has no budget."));
        mvc.perform(post("/api/budget/fixed-expenses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"X\", \"amount\": 1, \"categoryId\": " + income + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidAmountsAreRejected() throws Exception {
        put("/api/budget/income", "{\"amount\": -1}").andExpect(status().isBadRequest());
        put("/api/budget/categories/" + food, "{\"amount\": 1.234}").andExpect(status().isBadRequest());
        mvc.perform(post("/api/budget/fixed-expenses").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"\", \"amount\": 0, \"dayOfMonth\": 32}"))
                .andExpect(status().isBadRequest());
        put("/api/budget/categories/999999", "{\"amount\": 5}").andExpect(status().isNotFound());
    }

    @Test
    void theApiNeedsASignedInUser() throws Exception {
        mvc.perform(get("/api/budget").with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.anonymous()))
                .andExpect(status().isUnauthorized());
    }
}
