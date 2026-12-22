package com.mipisto;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Plan changes that arrive at the same moment, on a real PostgreSQL. Needs Docker; skipped without it. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class PlanConcurrencyPostgresTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void thousandEurosInTheBank() {
        jdbc.execute("TRUNCATE saving_plan, bank_account, bank_connection, app_user");
        jdbc.execute("INSERT INTO app_user (username, password_hash, created_at) VALUES ('owner', 'x', now())");
        jdbc.execute("INSERT INTO bank_connection (id, aspsp_name, aspsp_country, state, status, created_at) "
                + "VALUES (1, 'Bank', 'ES', 's', 'ACTIVE', now())");
        jdbc.execute("INSERT INTO bank_account (connection_id, uid, balance, balance_currency, balance_updated_at) "
                + "VALUES (1, 'u', 1000.00, 'EUR', now())");
    }

    private Long plan(String name) {
        return jdbc.queryForObject("INSERT INTO saving_plan (name, target_amount, saved_amount, created_at, updated_at) "
                + "VALUES (?, 100000, 0, now(), now()) RETURNING id", Long.class, name);
    }

    private int send(boolean create, String path, String body) throws Exception {
        return mvc.perform((create ? post(path) : put(path)).with(csrf()).with(user("owner"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
    }

    private List<Integer> atOnce(int count, IntFunction<Callable<Integer>> call) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(count)) {
            List<Future<Integer>> results = pool.invokeAll(IntStream.range(0, count).mapToObj(call).toList());
            return results.stream().map(Future::resultNow).toList();
        }
    }

    private BigDecimal setApart() {
        return jdbc.queryForObject("SELECT sum(saved_amount) FROM saving_plan", BigDecimal.class);
    }

    @Test
    void everyAcceptedAmountIsKept() throws Exception {
        Long id = plan("A");

        List<Integer> answers = atOnce(20, i -> () -> send(true, "/api/plans/" + id + "/money", "{\"amount\":10}"));

        assertThat(answers).containsOnly(200);
        assertThat(setApart()).isEqualByComparingTo("200.00");
    }

    @Test
    void theBalanceLimitHoldsAcrossPlansAndNewOnes() throws Exception {
        List<Long> ids = IntStream.range(0, 5).mapToObj(i -> plan("P" + i)).toList();

        List<Integer> answers = atOnce(10, i -> () -> i < 5
                ? send(true, "/api/plans/" + ids.get(i) + "/money", "{\"amount\":700}")
                : send(true, "/api/plans", "{\"name\":\"N" + i + "\",\"targetAmount\":900,\"savedAmount\":700}"));

        assertThat(answers.stream().filter(s -> s < 300)).hasSize(1);
        assertThat(setApart()).isEqualByComparingTo("700.00");
    }

    @Test
    void anOldFormCannotOverwriteNewerData() throws Exception {
        Long id = plan("A");
        send(true, "/api/plans/" + id + "/money", "{\"amount\":50}");

        int answer = send(false, "/api/plans/" + id, "{\"name\":\"B\",\"targetAmount\":500,\"savedAmount\":0,\"version\":0}");

        assertThat(answer).isEqualTo(400);
        assertThat(setApart()).isEqualByComparingTo("50.00");
        assertThat(send(false, "/api/plans/" + id, "{\"name\":\"B\",\"targetAmount\":500,\"savedAmount\":60,\"version\":1}")).isEqualTo(200);
    }
}
