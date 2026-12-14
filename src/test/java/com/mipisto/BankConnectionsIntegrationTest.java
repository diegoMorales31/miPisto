package com.mipisto;

import com.mipisto.entity.BankAccount;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.repository.BankAccountRepository;
import com.mipisto.repository.BankConnectionRepository;
import com.mipisto.service.BalanceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.support.TransactionTemplate;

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
    @Autowired
    private BankAccountRepository accounts;
    @Autowired
    private BalanceService balances;
    @Autowired
    private TransactionTemplate tx;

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

    @Test
    void aDisconnectedBankLeavesTheBalanceTotalsAndOnlyShownConnectionsCanBeDisconnected() {
        Long kept = connection("Santander", "dc-kept", true, true);
        Long gone = connection("Trade Republic", "dc-gone", true, true);
        Long failed = connection("Failed Bank", "dc-failed", false, false);
        connections.findById(failed).ifPresent(c -> { c.fail(); connections.save(c); });
        tx.executeWithoutResult(s -> {
            for (Long id : new Long[] {kept, gone}) {
                Long account = connections.findById(id).orElseThrow().getAccounts().getFirst().getId();
                accounts.updateBalance(account, new java.math.BigDecimal("100.00"), "EUR", EARLIER);
            }
        });

        assertThat(connections.markDisconnected(gone)).isEqualTo(1);
        assertThat(connections.markDisconnected(failed)).isZero();

        assertThat(status(gone)).isEqualTo(ConnectionStatus.DISCONNECTED);
        assertThat(status(failed)).isEqualTo(ConnectionStatus.FAILED);
        assertThat(balances.getSummary().totals().get("EUR")).isEqualByComparingTo("100.00");
    }
}
