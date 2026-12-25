package com.mipisto.service.impl;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.SourceResult;
import com.mipisto.dto.SyncResultDto;
import com.mipisto.entity.Transaction;
import com.mipisto.integration.PsuContext;
import com.mipisto.integration.TransactionSource;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.BalanceService;
import com.mipisto.service.CategorizationService;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Three callers can start a sync at any moment: the Sync button, the daily schedule and the bank login
 * callback. They run one at a time (a later one waits, then finds the transactions already stored), and
 * no database transaction stays open while a bank is being asked: each source is fetched first, then its
 * transactions are stored in one short transaction per account.
 */
@Service
public class TransactionSyncServiceImpl implements TransactionSyncService {

    private static final Logger log = LoggerFactory.getLogger(TransactionSyncServiceImpl.class);

    /** Opening the app syncs only when the last sync finished longer ago than this. */
    static final Duration ON_OPEN_MIN_INTERVAL = Duration.ofMinutes(15);

    private final List<TransactionSource> sources;
    private final TransactionRepository transactionRepository;
    private final CategorizationService categorizationService;
    private final BalanceService balanceService;
    private final TransactionOperations transactions;
    private final Clock clock;
    private final ReentrantLock running = new ReentrantLock(true);
    /** When the last sync finished (with or without problems); null until the first one since startup. */
    private volatile Instant lastFinished;

    public TransactionSyncServiceImpl(List<TransactionSource> sources,
                                      TransactionRepository transactionRepository,
                                      CategorizationService categorizationService,
                                      BalanceService balanceService,
                                      TransactionOperations transactions,
                                      Clock clock) {
        this.sources = sources;
        this.transactionRepository = transactionRepository;
        this.categorizationService = categorizationService;
        this.balanceService = balanceService;
        this.transactions = transactions;
        this.clock = clock;
    }

    /** A missing local config looks like "nothing new" on every sync; say it once, loudly, at startup. */
    @EventListener(ApplicationReadyEvent.class)
    public void warnIfNothingToSync() {
        if (sources.isEmpty()) {
            log.warn("No transaction source is active: Enable Banking is not configured (enablebanking.app-id) "
                    + "and the demo profile is off. Sync will import nothing. Is config/application.yml in the "
                    + "folder the app was started from?");
        }
    }

    @Override
    public SyncResultDto sync(SyncReason reason, PsuContext psu) {
        PsuContext user = reason.userPresent() ? psu : null;
        LocalDate today = LocalDate.now(clock);
        LocalDate from = today.minusDays(reason.days());
        if (reason != SyncReason.ON_OPEN) {
            return sync(from, today, user);
        }
        // Opening the app must never queue behind a running sync or repeat one that just finished.
        Instant last = lastFinished;
        if (last != null && last.plus(ON_OPEN_MIN_INTERVAL).isAfter(clock.instant())) {
            return SyncResultDto.skippedResult();
        }
        if (!running.tryLock()) {
            return SyncResultDto.skippedResult();
        }
        try {
            return syncAllSources(from, today, user);
        } finally {
            running.unlock();
        }
    }

    /** Both dates inclusive, background reads. Waits while another sync runs. */
    SyncResultDto sync(LocalDate from, LocalDate to) {
        return sync(from, to, null);
    }

    private SyncResultDto sync(LocalDate from, LocalDate to, PsuContext psu) {
        if (!running.tryLock()) {
            log.info("Another sync is running; waiting for it to finish");
            running.lock();
        }
        try {
            return syncAllSources(from, to, psu);
        } finally {
            running.unlock();
        }
    }

    private SyncResultDto syncAllSources(LocalDate from, LocalDate to, PsuContext psu) {
        int imported = 0;
        // One line per problem, even when transactions and balance fail for the same reason.
        Set<String> problems = new LinkedHashSet<>();
        for (TransactionSource source : sources) {
            SourceResult result;
            try {
                result = source.fetchTransactions(from, to, psu);
                problems.addAll(result.problems());
            } catch (RuntimeException e) {
                // One failing source must not block the others; say so instead of reporting "up to date".
                log.error("Could not fetch transactions from source '{}'", source.name(), e);
                problems.add("Could not read transactions from " + source.name() + ". Try again later.");
                continue;
            }
            for (SourceResult.Batch batch : result.batches()) {
                String label = batch.label() != null ? batch.label() : source.name();
                try {
                    Stored stored = store(source, batch, to);
                    imported += stored.imported();
                    if (stored.refused() > 0) {
                        problems.add(label + ": " + SourceResult.skippedMessage(stored.refused()));
                    }
                    log.info("{}: {} fetched, {} new", label, batch.transactions().size(), stored.imported());
                } catch (RuntimeException e) {
                    // The other accounts keep what they stored; this one is read again by the next sync.
                    log.error("Could not save transactions from {}", label, e);
                    problems.add("Could not save transactions from " + label + ". Try again later.");
                }
            }
        }
        try {
            problems.addAll(balanceService.refreshBalances(psu));
        } catch (RuntimeException e) {
            log.error("Could not store the balances", e);
            problems.add("Could not update the balance. Try again later.");
        }
        lastFinished = clock.instant();
        log.info("Sync {} → {} ({}): {} new transactions, {} problem(s)", from, to,
                psu != null ? "user present" : "background", imported, problems.size());
        return new SyncResultDto(imported, List.copyOf(problems));
    }

    private record Stored(int imported, int refused) {
    }

    /**
     * Stores an account's transactions in one database transaction. When the database refuses the data of
     * one of them, stores them one by one instead, so only the bad ones are left out. Any other failure
     * (the database is down) is thrown, and the account does not count as synced.
     */
    private Stored store(TransactionSource source, SourceResult.Batch batch, LocalDate to) {
        try {
            Integer imported = transactions.execute(status -> {
                int count = store(source.name(), batch.transactions());
                source.stored(batch, to);
                return count;
            });
            return new Stored(imported == null ? 0 : imported, 0);
        } catch (DataIntegrityViolationException e) {
            log.warn("The database refused a transaction from '{}'; storing them one by one", source.name());
        }
        int imported = 0;
        int refused = 0;
        for (ImportedTransaction t : batch.transactions()) {
            try {
                Integer count = transactions.execute(status -> store(source.name(), List.of(t)));
                imported += count == null ? 0 : count;
            } catch (DataIntegrityViolationException e) {
                refused++;
                // Not the database's message: it can quote the transaction.
                log.error("Skipped a transaction of {} from '{}' the database refused (SQL state {})", t.bookingDate(),
                        source.name(), e.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : "unknown");
            }
        }
        transactions.executeWithoutResult(status -> source.stored(batch, to));
        return new Stored(imported, refused);
    }

    /** Runs inside a database transaction. */
    private int store(String sourceName, List<ImportedTransaction> fetched) {
        int stored = 0;
        for (ImportedTransaction t : fetched) {
            if (transactionRepository.existsBySourceAndExternalId(sourceName, t.externalId())) {
                continue;
            }
            Transaction transaction = new Transaction(sourceName, t.externalId(), t.bookingDate(),
                    t.amount(), t.currency(), t.description(), t.merchant());
            transaction.assignCategory(categorizationService.categorize(t.description(), t.merchant(), t.amount()));
            transactionRepository.save(transaction);
            stored++;
        }
        return stored;
    }
}
