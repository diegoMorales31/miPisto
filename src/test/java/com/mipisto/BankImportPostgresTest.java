package com.mipisto;

import com.mipisto.dto.SyncResultDto;
import com.mipisto.entity.Transaction;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.BankConnectionService;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The whole import, from a fake Enable Banking server to a real PostgreSQL (H2 accepts data PostgreSQL
 * refuses, such as null characters). Needs Docker; skipped without it.
 */
@SpringBootTest(properties = {"enablebanking.app-id=test-app", "enablebanking.read-timeout=1s"})
@Testcontainers(disabledWithoutDocker = true)
@Timeout(30)
class BankImportPostgresTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    private static final FakeBank BANK = new FakeBank();
    private static final TestClock CLOCK = new TestClock();

    @DynamicPropertySource
    static void enableBanking(DynamicPropertyRegistry registry) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        Path key = Files.createTempFile("mipisto-test", ".pem");
        key.toFile().deleteOnExit();
        Files.writeString(key, "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");
        registry.add("enablebanking.key-path", key::toString);
        registry.add("enablebanking.api-url", BANK::url);
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }

    @Autowired
    private BankConnectionService bankService;
    @Autowired
    private TransactionSyncService syncService;
    @Autowired
    private TransactionRepository transactions;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanStart() {
        BANK.reset();
        CLOCK.now = Instant.parse("2026-12-22T09:00:00Z");
        jdbc.execute("TRUNCATE transactions, bank_account, bank_connection");
        connect();
    }

    @AfterAll
    static void stopBank() {
        BANK.stop();
    }

    private void connect() {
        bankService.startConnection("Fake Bank");
        assertThat(bankService.completeConnection("code", BANK.lastState, null, null)).isEqualTo(1);
    }

    private List<String> stored() {
        return transactions.findAll().stream().map(Transaction::getDescription).sorted().toList();
    }

    // --- one bad transaction ---

    @Test
    void transactionsThatCannotBeReadAreSkippedAndReportedWhileTheRestAreStored() {
        BANK.transactions = List.of(
                tx("r1", "10.00", "DBIT", "2026-12-20", "GOOD ONE"),
                tx("r2", "1,50", "DBIT", "2026-12-20", "BAD AMOUNT"),
                tx("r3", "2.00", "DBIT", "2026-13-45", "BAD DATE"),
                tx("r4", "99999999999999999999.00", "DBIT", "2026-12-20", "TOO BIG FOR THE DATABASE"),
                tx("r5", "20.00", "DBIT", "2026-12-20", "GOOD TWO"));

        SyncResultDto result = syncService.sync(SyncReason.MANUAL);

        assertThat(stored()).containsExactly("GOOD ONE", "GOOD TWO");
        assertThat(result.imported()).isEqualTo(2);
        assertThat(result.problems()).isNotEmpty().allMatch(p -> p.startsWith("Fake Bank: ") && p.contains("skipped"));
    }

    @Test
    void longReferencesAndNullCharactersAreStoredOnce() {
        BANK.transactions = List.of(
                tx("R".repeat(300), "1.00", "DBIT", "2026-12-20", "LONG A"),
                tx("R".repeat(299) + "X", "1.00", "DBIT", "2026-12-20", "LONG B"),
                tx("r2", "1.00", "DBIT", "2026-12-20", "NU\\u0000LL"));

        SyncResultDto first = syncService.sync(SyncReason.MANUAL);
        SyncResultDto again = syncService.sync(SyncReason.MANUAL);

        assertThat(first.problems()).isEmpty();
        assertThat(stored()).containsExactly("LONG A", "LONG B", "NULL");
        assertThat(again.imported()).isZero();
    }

    @Test
    void aTransactionWithoutADirectionIsNeverGuessedToBeIncome() {
        BANK.transactions = List.of(
                tx("r1", "33.00", null, "2026-12-20", "GYM"),
                tx("r2", "-12.00", null, "2026-12-20", "SIGNED"));

        SyncResultDto result = syncService.sync(SyncReason.MANUAL);

        assertThat(transactions.findAll()).singleElement().satisfies(t -> {
            assertThat(t.getDescription()).isEqualTo("SIGNED");
            assertThat(t.getAmount()).isEqualByComparingTo("-12.00");
        });
        assertThat(result.problems()).singleElement().asString().contains("1 transaction");
    }

    // --- a bank that does not answer ---

    @Test
    void aBankThatStopsAnsweringEndsTheSyncWithAProblemInsteadOfBlockingIt() {
        BANK.delay = Duration.ofSeconds(8);
        long start = System.nanoTime();

        SyncResultDto result = syncService.sync(SyncReason.DAILY);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(6));
        assertThat(result.problems()).isNotEmpty();
    }

    @Test
    void bankLoginsWaitingForTheBankDoNotUseUpTheDatabaseConnections() throws Exception {
        BANK.delay = Duration.ofMillis(900);
        try (ExecutorService users = Executors.newFixedThreadPool(20)) {
            List<CompletableFuture<Void>> logins = IntStream.range(0, 20).mapToObj(i -> CompletableFuture.runAsync(() -> {
                try {
                    bankService.startConnection("Fake Bank");
                } catch (BankConnectionException e) {
                    // The outcome of the login is not what is tested here.
                }
            }, users)).toList();
            Thread.sleep(300);

            long start = System.nanoTime();
            transactions.count();
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(300));
            CompletableFuture.allOf(logins.toArray(CompletableFuture[]::new)).join();
        }
    }

    // --- time without syncing ---

    @Test
    void afterALongPauseTheNextSyncReadsBackToTheLastOne() {
        syncService.sync(SyncReason.MANUAL);
        CLOCK.now = CLOCK.now.plus(Duration.ofDays(30));
        BANK.requests.clear();

        syncService.sync(SyncReason.DAILY);

        assertThat(BANK.firstDateFrom()).isBeforeOrEqualTo(LocalDate.of(2026, 12, 22));
    }

    @Test
    void aFailedSyncDoesNotCountAsTheLastOne() {
        syncService.sync(SyncReason.MANUAL);
        CLOCK.now = CLOCK.now.plus(Duration.ofDays(15));
        BANK.failing = true;
        syncService.sync(SyncReason.DAILY);
        BANK.failing = false;
        CLOCK.now = CLOCK.now.plus(Duration.ofDays(15));
        BANK.requests.clear();

        syncService.sync(SyncReason.DAILY);

        assertThat(BANK.firstDateFrom()).isBeforeOrEqualTo(LocalDate.of(2026, 12, 22));
    }

    @Test
    void aDailyRoutineStillReadsOnlyTheRecentDays() {
        syncService.sync(SyncReason.MANUAL);
        BANK.requests.clear();

        syncService.sync(SyncReason.DAILY);

        assertThat(BANK.firstDateFrom()).isEqualTo(LocalDate.of(2026, 12, 12));
    }

    @Test
    void aPauseLongerThanTheBankAllowsIsReportedEvenAfterReconnecting() {
        syncService.sync(SyncReason.MANUAL);
        CLOCK.now = CLOCK.now.plus(Duration.ofDays(120));
        connect();

        SyncResultDto result = syncService.sync(SyncReason.AFTER_CONNECT);
        assertThat(result.problems()).singleElement().asString().contains("may be missing");
        assertThat(syncService.sync(SyncReason.DAILY).problems()).as("said once").isEmpty();
    }

    // --- balances and reconnecting ---

    @Test
    void aBalanceThatCannotBeReadIsReported() {
        BANK.balance = "garbage";

        assertThat(syncService.sync(SyncReason.MANUAL).problems()).singleElement().asString().contains("balance");
    }

    @Test
    void reconnectingClosesTheSessionItReplacesAndKeepsTheNewOne() {
        String old = BANK.lastSession;

        connect();

        assertThat(BANK.requests).contains("DELETE /sessions/" + old).doesNotContain("DELETE /sessions/" + BANK.lastSession);
        assertThat(jdbc.queryForList("SELECT status FROM bank_connection ORDER BY id", String.class))
                .containsExactly("REPLACED", "ACTIVE");
    }

    @Test
    void aBankLoginCannotBeCompletedTwice() {
        assertThatThrownBy(() -> bankService.completeConnection("code", BANK.lastState, null, null))
                .isInstanceOf(BankConnectionException.class).hasMessageContaining("not valid any more");
    }

    // --- the fake bank and clock ---

    private static String tx(String ref, String amount, String indicator, String date, String description) {
        return """
                {"entry_reference":"%s","transaction_amount":{"amount":"%s","currency":"EUR"},%s
                 "status":"BOOK","booking_date":"%s","remittance_information":["%s"]}"""
                .formatted(ref, amount, indicator == null ? "" : "\"credit_debit_indicator\":\"" + indicator + "\",",
                        date, description);
    }

    private static final class TestClock extends Clock {
        private volatile Instant now = Instant.parse("2026-12-22T09:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Europe/Madrid");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static final class FakeBank {
        private final HttpServer server;
        private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();
        private final List<String> requests = new CopyOnWriteArrayList<>();
        private volatile List<String> transactions = List.of();
        private volatile String balance = "1000.00";
        private volatile Duration delay = Duration.ZERO;
        private volatile boolean failing;
        private volatile String lastState;
        private volatile String lastSession;

        FakeBank() {
            try {
                server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            server.setExecutor(threads);
            server.createContext("/", this::answer);
            server.start();
        }

        String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        void stop() {
            server.stop(0);
            threads.shutdownNow();
        }

        void reset() {
            requests.clear();
            transactions = List.of();
            balance = "1000.00";
            delay = Duration.ZERO;
            failing = false;
        }

        LocalDate firstDateFrom() {
            return requests.stream().filter(r -> r.contains("date_from=")).findFirst()
                    .map(r -> LocalDate.parse(r.replaceAll(".*date_from=([0-9-]+).*", "$1"))).orElseThrow();
        }

        private void answer(HttpExchange exchange) throws IOException {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String path = exchange.getRequestURI().getPath();
            requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            String json;
            if (path.equals("/aspsps")) {
                json = "{\"aspsps\":[{\"name\":\"Fake Bank\",\"country\":\"ES\",\"psu_types\":[\"personal\"]}]}";
            } else if (path.equals("/auth")) {
                lastState = body.replaceAll("(?s).*\"state\"\\s*:\\s*\"([^\"]+)\".*", "$1");
                json = "{\"url\":\"https://bank.example/login\"}";
            } else if (path.equals("/sessions")) {
                lastSession = UUID.randomUUID().toString();
                json = """
                        {"session_id":"%s","access":{"valid_until":"2099-01-01T00:00:00Z"},
                         "accounts":[{"uid":"%s","identification_hash":"hash-1","name":"Main","currency":"EUR"}]}"""
                        .formatted(lastSession, UUID.randomUUID());
            } else if (path.endsWith("/transactions")) {
                json = "{\"transactions\":[" + String.join(",", new ArrayList<>(transactions)) + "]}";
            } else if (path.endsWith("/balances")) {
                json = "{\"balances\":[{\"balance_type\":\"CLAV\",\"balance_amount\":{\"amount\":\"" + balance
                        + "\",\"currency\":\"EUR\"}}]}";
            } else {
                json = "{\"message\":\"OK\"}";
            }
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(failing ? 503 : 200, bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
    }
}
