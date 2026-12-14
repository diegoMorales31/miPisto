package com.mipisto;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.SourceResult;
import com.mipisto.dto.SyncResultDto;
import com.mipisto.entity.BankAccount;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.integration.PsuContext;
import com.mipisto.integration.TransactionSource;
import com.mipisto.repository.BankAccountRepository;
import com.mipisto.repository.BankConnectionRepository;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sync against the real Spring transaction setup and an in-memory database. Not @Transactional on purpose:
 * what is tested here is what gets committed.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:synctest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
class SyncIntegrationTest {

    private static final int FETCHED = 20;

    /** A bank that takes a while to answer, and counts how many syncs are inside it at once. */
    static class SlowSource implements TransactionSource {
        final AtomicInteger inside = new AtomicInteger();
        final AtomicInteger mostInsideAtOnce = new AtomicInteger();

        @Override
        public String name() {
            return "slow-test";
        }

        @Override
        public SourceResult fetchTransactions(LocalDate from, LocalDate to, PsuContext psu) {
            mostInsideAtOnce.accumulateAndGet(inside.incrementAndGet(), Math::max);
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                inside.decrementAndGet();
            }
            List<ImportedTransaction> result = new ArrayList<>();
            for (int i = 0; i < FETCHED; i++) {
                result.add(new ImportedTransaction("tx-" + i, to, new BigDecimal("-1.00"), "EUR", "SHOP " + i, null));
            }
            return SourceResult.ok(result);
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        SlowSource slowSource() {
            return new SlowSource();
        }
    }

    @Autowired
    private TransactionSyncService syncService;
    @Autowired
    private SlowSource slowSource;
    @Autowired
    private TransactionRepository transactionRepository;
    @Autowired
    private BankConnectionRepository connectionRepository;
    @Autowired
    private BankAccountRepository accountRepository;
    @Autowired
    private TransactionTemplate tx;

    @Test
    void syncsStartedTogetherRunOneAfterTheOtherAndStoreEachTransactionOnce() throws Exception {
        // The Sync button and the daily schedule, at the same moment.
        CountDownLatch start = new CountDownLatch(1);
        CompletableFuture<SyncResultDto> button = CompletableFuture.supplyAsync(() -> await(start, SyncReason.MANUAL));
        CompletableFuture<SyncResultDto> schedule = CompletableFuture.supplyAsync(() -> await(start, SyncReason.DAILY));
        start.countDown();

        SyncResultDto first = button.get(10, TimeUnit.SECONDS);
        SyncResultDto second = schedule.get(10, TimeUnit.SECONDS);

        assertThat(slowSource.mostInsideAtOnce.get()).isEqualTo(1);
        assertThat(first.problems()).isEmpty();
        assertThat(second.problems()).isEmpty();
        assertThat(first.imported() + second.imported()).isEqualTo(FETCHED);
        assertThat(transactionRepository.findAll().stream().filter(t -> t.getSource().equals("slow-test")))
                .hasSize(FETCHED);
    }

    private SyncResultDto await(CountDownLatch start, SyncReason reason) {
        try {
            start.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return syncService.sync(reason);
    }

    @Test
    void expiryAndBalancesAreStoredWithoutAnOpenTransaction() {
        BankConnection connection = new BankConnection("Banco Test", "ES", "state-expiry-test");
        connection.activate("session-expiry-test", Instant.parse("2027-06-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z"));
        connection.addAccount(new BankAccount("uid-expiry-test", null, "ES00 **** 0000", "Cuenta", "EUR"));
        Long connectionId = connectionRepository.save(connection).getId();
        Long accountId = tx.execute(s -> connectionRepository.findById(connectionId).orElseThrow()
                .getAccounts().getFirst().getId());

        // What the balance refresh and the transaction source do after asking the bank, outside any transaction.
        tx.executeWithoutResult(s -> accountRepository.updateBalance(
                accountId, new BigDecimal("321.09"), "EUR", Instant.parse("2026-12-14T07:00:00Z")));
        assertThat(connectionRepository.markExpired(connectionId)).isEqualTo(1);
        assertThat(connectionRepository.markExpired(connectionId)).as("only an active connection changes").isZero();

        assertThat(connectionRepository.findById(connectionId).orElseThrow().getStatus())
                .isEqualTo(ConnectionStatus.EXPIRED);
        assertThat(accountRepository.findById(accountId).orElseThrow().getBalance()).isEqualByComparingTo("321.09");
    }
}
