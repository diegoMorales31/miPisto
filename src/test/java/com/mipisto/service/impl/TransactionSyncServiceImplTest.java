package com.mipisto.service.impl;

import com.mipisto.service.BalanceService;
import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.SourceResult;
import com.mipisto.dto.SyncResultDto;
import com.mipisto.entity.Category;
import com.mipisto.entity.CategoryType;
import com.mipisto.entity.Transaction;
import com.mipisto.integration.PsuContext;
import com.mipisto.integration.TransactionSource;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.CategorizationService;
import com.mipisto.service.SyncReason;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionSyncServiceImplTest {

    private final TransactionRepository repository = mock(TransactionRepository.class);
    private final CategorizationService categorization = mock(CategorizationService.class);
    private final BalanceService balanceService = mock(BalanceService.class);
    private final Category groceries = new Category("Groceries", "#000000", CategoryType.SPENDING);
    private final LocalDate from = LocalDate.of(2026, 11, 1);
    private final LocalDate to = LocalDate.of(2026, 11, 30);

    /** 14 Dec 2026, 07:00 in Madrid. */
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-14T06:00:00Z"), ZoneId.of("Europe/Madrid"));

    private TransactionSyncServiceImpl service(List<TransactionSource> sources) {
        return new TransactionSyncServiceImpl(sources, repository, categorization, balanceService,
                TransactionOperations.withoutTransaction(), clock);
    }

    private static TransactionSource source(String name, List<ImportedTransaction> transactions) {
        TransactionSource s = mock(TransactionSource.class);
        when(s.name()).thenReturn(name);
        when(s.fetchTransactions(any(), any(), any())).thenReturn(SourceResult.ok(transactions));
        return s;
    }

    private static ImportedTransaction imported(String id) {
        return new ImportedTransaction(id, LocalDate.of(2026, 11, 3), new BigDecimal("-64.35"),
                "EUR", "MERCADONA VALENCIA", "MERCADONA");
    }

    @Test
    void storesOnlyNewTransactionsCategorized() {
        when(repository.existsBySourceAndExternalId("bank", "a")).thenReturn(true);
        when(categorization.categorize(any(), any(), any())).thenReturn(groceries);
        var service = service(List.of(source("bank", List.of(imported("a"), imported("b")))));

        SyncResultDto result = service.sync(from, to);

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.problems()).isEmpty();
        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);
        verify(repository).save(saved.capture());
        verify(balanceService).refreshBalances(null);
        assertThat(saved.getValue().getExternalId()).isEqualTo("b");
        assertThat(saved.getValue().getCategory()).isSameAs(groceries);
    }

    @Test
    void failingSourceDoesNotBlockOthers() {
        TransactionSource broken = mock(TransactionSource.class);
        when(broken.name()).thenReturn("broken");
        when(broken.fetchTransactions(any(), any(), any())).thenThrow(new IllegalStateException("bank down"));
        when(categorization.categorize(any(), any(), any())).thenReturn(groceries);
        var service = service(List.of(broken, source("bank", List.of(imported("x")))));

        SyncResultDto result = service.sync(from, to);
        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.problems()).containsExactly("Could not read transactions from broken. Try again later.");
        verify(repository, times(1)).save(any());
    }

    @Test
    void problemsReportedByASourceReachTheResultInsteadOfUpToDate() {
        TransactionSource bank = mock(TransactionSource.class);
        when(bank.name()).thenReturn("enablebanking");
        when(bank.fetchTransactions(any(), any(), any())).thenReturn(new SourceResult(List.of(),
                List.of("Banco Santander: bank access has expired. Reconnect your bank to keep syncing.")));
        var service = service(List.of(bank));

        SyncResultDto result = service.sync(from, to);

        assertThat(result.imported()).isZero();
        assertThat(result.problems()).singleElement().asString().startsWith("Banco Santander: bank access has expired");
        verify(balanceService).refreshBalances(null);
    }

    @Test
    void aSourceThatCannotBeSavedIsReportedAndTheOthersKeepTheirTransactions() {
        when(categorization.categorize(any(), any(), any())).thenReturn(groceries);
        when(repository.save(argThat(t -> t != null && t.getSource().equals("broken-db"))))
                .thenThrow(new IllegalStateException("constraint violated"));
        var service = service(List.of(
                source("bank", List.of(imported("a"))), source("broken-db", List.of(imported("b")))));

        SyncResultDto result = service.sync(from, to);

        assertThat(result.imported()).isEqualTo(1);
        assertThat(result.problems()).containsExactly("Could not save transactions from broken-db. Try again later.");
        verify(balanceService).refreshBalances(null);
    }

    @Test
    void eachReasonLooksBackItsOwnNumberOfDaysEndingToday() {
        TransactionSource bank = source("bank", List.of());
        var service = service(List.of(bank));
        LocalDate today = LocalDate.of(2026, 12, 14);

        service.sync(SyncReason.MANUAL);
        service.sync(SyncReason.DAILY);
        service.sync(SyncReason.AFTER_CONNECT);

        verify(bank, times(2)).fetchTransactions(eq(today.minusDays(90)), eq(today), any());
        verify(bank).fetchTransactions(eq(today.minusDays(10)), eq(today), any());
    }

    @Test
    void justAfterMidnightInMadridTheWindowEndsOnTheMadridDateNotTheUtcOne() {
        // 00:30 on 1 Jan 2027 in Madrid is still 31 Dec 2026 in UTC.
        Clock newYear = Clock.fixed(Instant.parse("2026-12-31T23:30:00Z"), ZoneId.of("Europe/Madrid"));
        TransactionSource bank = source("bank", List.of());
        var service = new TransactionSyncServiceImpl(List.of(bank), repository, categorization, balanceService,
                TransactionOperations.withoutTransaction(), newYear);

        service.sync(SyncReason.DAILY);

        verify(bank).fetchTransactions(LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 1), null);
    }

    // --- user present and the sync on opening the app ---

    private static final PsuContext BROWSER = new PsuContext("127.0.0.1", "Mozilla/5.0", null, null, null, null, null);

    /** A clock the test can move forward. */
    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Europe/Madrid");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void syncsTheUserStartsPassTheirBrowserOnButTheScheduledOneNeverDoes() {
        TransactionSource bank = source("bank", List.of());
        var service = service(List.of(bank));

        service.sync(SyncReason.MANUAL, BROWSER);
        verify(bank).fetchTransactions(any(), any(), eq(BROWSER));
        verify(balanceService).refreshBalances(BROWSER);

        service.sync(SyncReason.DAILY, BROWSER);
        verify(bank).fetchTransactions(any(), any(), org.mockito.ArgumentMatchers.isNull());
        verify(balanceService).refreshBalances(null);
    }

    @Test
    void openingTheAppSkipsTheBankWhenTheLastSyncIsRecentButTheSyncButtonNeverDoes() {
        MovableClock clock = new MovableClock(Instant.parse("2026-12-14T10:00:00Z"));
        TransactionSource bank = source("bank", List.of());
        var service = new TransactionSyncServiceImpl(List.of(bank), repository, categorization, balanceService,
                TransactionOperations.withoutTransaction(), clock);

        assertThat(service.sync(SyncReason.ON_OPEN, BROWSER).skipped()).isFalse();      // first since startup
        clock.advance(Duration.ofMinutes(14));
        assertThat(service.sync(SyncReason.ON_OPEN, BROWSER).skipped()).isTrue();       // too soon
        assertThat(service.sync(SyncReason.MANUAL, BROWSER).skipped()).isFalse();       // the button always syncs
        clock.advance(Duration.ofMinutes(15));
        assertThat(service.sync(SyncReason.ON_OPEN, BROWSER).skipped()).isFalse();      // long enough after it

        verify(bank, times(3)).fetchTransactions(any(), any(), any());
    }
}
