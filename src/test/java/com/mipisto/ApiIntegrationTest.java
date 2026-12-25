package com.mipisto;

import com.mipisto.entity.AppUser;
import com.mipisto.entity.Category;
import com.mipisto.entity.Transaction;
import com.mipisto.repository.AppUserRepository;
import com.mipisto.repository.CategoryRepository;
import com.mipisto.repository.TransactionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The JSON API used by the React frontend, against the real Spring setup and an in-memory database. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:apitest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "owner")
class ApiIntegrationTest {

    private static final String PASSWORD = "the owner password";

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

    private Long groceryTxId;

    @BeforeEach
    void seed() {
        userRepository.save(new AppUser("owner", passwordEncoder.encode(PASSWORD), Instant.now()));
        add("1", "2026-11-01", "1000.00", "NOMINA ACME", "Income");
        add("2", "2026-11-02", "-100.00", "TRASPASO AHORRO", "Transfers");
        groceryTxId = add("3", "2026-11-03", "-50.00", "ZZ SHOP ONE", "Groceries");
        add("4", "2026-11-05", "-20.00", "ZZ SHOP TWO", "Food");
        add("5", "2026-11-10", "-30.00", "ZZ SHOP THREE", "Groceries");
        add("6", "2026-10-15", "-40.00", "ZZ SHOP FOUR", "Food");
    }

    private Long add(String id, String date, String amount, String description, String category) {
        Transaction t = new Transaction("test", id, LocalDate.parse(date), new BigDecimal(amount), "EUR",
                description, null);
        Category c = categoryRepository.findByName(category).orElseThrow();
        t.assignCategory(c);
        return transactionRepository.save(t).getId();
    }

    @Test
    void transactionsOfAMonth() throws Exception {
        mvc.perform(get("/api/transactions").param("month", "2026-11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-11"))
                .andExpect(jsonPath("$.transactions", hasSize(5)))
                .andExpect(jsonPath("$.totalSpent").value(100.00))
                .andExpect(jsonPath("$.totalIncome").value(1000.00));
    }

    @Test
    void summaryHasCategoriesLargestFirstAndSixMonthTrend() throws Exception {
        mvc.perform(get("/api/summary").param("month", "2026-11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spent").value(100.00))
                .andExpect(jsonPath("$.net").value(900.00))
                .andExpect(jsonPath("$.byCategory", hasSize(2)))
                .andExpect(jsonPath("$.byCategory[0].name").value("Groceries"))
                .andExpect(jsonPath("$.byCategory[0].amount").value(80.00))
                .andExpect(jsonPath("$.byCategory[0].color").value("#76B041"))
                .andExpect(jsonPath("$.byCategory[1].name").value("Food"))
                .andExpect(jsonPath("$.trend", hasSize(6)))
                .andExpect(jsonPath("$.trend[0].month").value("2026-06"))
                .andExpect(jsonPath("$.trend[4].month").value("2026-10"))
                .andExpect(jsonPath("$.trend[4].spent").value(40.00))
                .andExpect(jsonPath("$.trend[5].income").value(1000.00));
    }

    @Test
    void badMonthIsA400ProblemNotAnErrorPage() throws Exception {
        mvc.perform(get("/api/transactions").param("month", "november"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    /** Needs a new context: with(csrf()) in any earlier test replaces the real cookie repository in the shared one. */
    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.BEFORE_METHOD)
    void changeCategoryNeedsCsrfAndAcceptsTheCookieTokenInAHeader() throws Exception {
        Long food = categoryRepository.findByName("Food").orElseThrow().getId();
        String body = "{\"categoryId\":" + food + "}";

        mvc.perform(put("/api/transactions/{id}/category", groceryTxId)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        // What the React app does: read the XSRF-TOKEN cookie, send it back in the X-XSRF-TOKEN header.
        Cookie token = mvc.perform(get("/api/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        org.assertj.core.api.Assertions.assertThat(token).isNotNull();
        mvc.perform(put("/api/transactions/{id}/category", groceryTxId)
                        .cookie(token).header("X-XSRF-TOKEN", token.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction.categoryName").value("Food"))
                .andExpect(jsonPath("$.transaction.manuallyCategorized").value(true));
    }

    @Test
    void unknownTransactionIs404Problem() throws Exception {
        mvc.perform(put("/api/transactions/{id}/category", 999_999).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"categoryId\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(containsString("999999")));
    }

    @Test
    void syncReportsImportedCount() throws Exception {
        mvc.perform(post("/api/sync").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(greaterThanOrEqualTo(0)))
                .andExpect(jsonPath("$.problems", hasSize(0)));
    }

    @Test
    void balanceIsEmptyWithoutLinkedAccounts() throws Exception {
        mvc.perform(get("/api/balance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.empty").value(true))
                .andExpect(jsonPath("$.accounts", hasSize(0)));
    }

    @Test
    void bankEndpointsSayWhenEnableBankingIsNotConfigured() throws Exception {
        mvc.perform(get("/api/bank/connections"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));
        mvc.perform(get("/api/bank/banks"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(containsString("not configured")));
    }

    @Test
    void meAndPasswordChange() throws Exception {
        mvc.perform(get("/api/me")).andExpect(jsonPath("$.username").value("owner"));
        mvc.perform(post("/api/account/password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong one\",\"newPassword\":\"a new long password\",\"confirmPassword\":\"a new long password\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("current password")));
        mvc.perform(post("/api/account/password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"a new long password\",\"confirmPassword\":\"a new long password\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void plansCreateAddMoneyEditAndDelete() throws Exception {
        String created = mvc.perform(post("/api/plans").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Trip to Japan\",\"targetAmount\":5000,\"savedAmount\":3200,\"dueDate\":\"2099-06-15\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.progress").value(64))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(created.replaceAll(".*\"id\":(\\d+).*", "$1"));

        mvc.perform(post("/api/plans/{id}/money", id).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1800}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REACHED"))
                .andExpect(jsonPath("$.progress").value(100));
        mvc.perform(post("/api/plans/{id}/money", id).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":-6000}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("at most 5000.00")));
        mvc.perform(put("/api/plans/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Japan, 2 weeks\",\"targetAmount\":7000,\"savedAmount\":5000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Japan, 2 weeks"))
                .andExpect(jsonPath("$.dueDate").doesNotExist())
                .andExpect(jsonPath("$.progress").value(71));
        mvc.perform(get("/api/plans")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/plans/funds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.setApart").value(5000))
                .andExpect(jsonPath("$.balance").doesNotExist())
                .andExpect(jsonPath("$.free").doesNotExist());
        mvc.perform(delete("/api/plans/{id}", id).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/plans")).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void planValidationMessagesAreReadable() throws Exception {
        mvc.perform(post("/api/plans").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"targetAmount\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors", hasSize(2)));
        mvc.perform(post("/api/plans").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bike\",\"targetAmount\":10.555}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("2 decimals")));
        mvc.perform(post("/api/plans/{id}/money", 424242).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":5}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void disconnectNeedsCsrfAndSaysWhenEnableBankingIsNotConfigured() throws Exception {
        mvc.perform(delete("/api/bank/connections/{id}", 1)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/bank/connections/{id}", 1).with(csrf()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(containsString("not configured")));
    }

    @Test
    void invalidInputIsExplainedWithoutJavaNames() throws Exception {
        mvc.perform(get("/api/transactions").param("month", "nonsense"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The value of 'month' is not valid."));
        mvc.perform(post("/api/plans").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bike\",\"targetAmount\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The request could not be read. Check the values and try again."));
    }
}
