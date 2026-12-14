package com.mipisto;

import com.mipisto.entity.BankAccount;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.repository.BankConnectionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Bank connection data against the real schema (Flyway migrations on an in-memory database). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:bankconnectionstest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
class BankConnectionsIntegrationTest {

    private static final Instant LATER = Instant.parse("2099-01-01T00:00:00Z");
    private static final Instant EARLIER = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired
    private BankConnectionRepository connections;
    @Autowired
    private DataSource dataSource;

    private Long connection(String bank, String state, boolean withAccount, boolean activate) {
        BankConnection c = new BankConnection(bank, "ES", state);
        if (activate) {
            c.activate("session-" + state, LATER, EARLIER);
        }
        if (withAccount) {
            c.addAccount(new BankAccount("uid-" + state, null, "ES00 **** 0000", "Cuenta", "EUR"));
        }
        return connections.save(c).getId();
    }

    private ConnectionStatus status(Long id) {
        return connections.findById(id).orElseThrow().getStatus();
    }

    @Test
    void migrationV7FailsOnlyCurrentConnectionsThatHaveNoAccount() {
        Long working = connection("Santander", "v7-working", true, true);
        Long empty = connection("Trade Republic", "v7-empty", false, true);
        Long pending = connection("Pending Bank", "v7-pending", false, false);

        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V7__fail_connections_without_accounts.sql"))
                .execute(dataSource);

        assertThat(status(working)).isEqualTo(ConnectionStatus.ACTIVE);
        assertThat(status(empty)).isEqualTo(ConnectionStatus.FAILED);
        assertThat(status(pending)).as("a login still in progress is left alone").isEqualTo(ConnectionStatus.PENDING);
    }
}
