package com.mipisto.service.impl;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.SourceResult;
import com.mipisto.dto.SyncResultDto;
import com.mipisto.entity.Transaction;
import com.mipisto.integration.TransactionSource;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.BalanceService;
import com.mipisto.service.CategorizationService;
import com.mipisto.service.SyncReason;
import com.mipisto.service.TransactionSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Three callers can start a sync at any moment: the Sync button, the daily schedule and the bank login
 * callback. They run one at a time (a later one waits, then finds the transactions already stored), and
 * no database transaction stays open while a bank is being asked: each source is fetched first, then its
 * new transactions are stored in one short transaction of their own.
 */
@Service
public class TransactionSyncServiceImpl implements TransactionSyncService {

    private static final Logger log = LoggerFactory.getLogger(TransactionSyncServiceImpl.class);

    private final List<TransactionSource> sources;
    private final TransactionRepository transactionRepository;
    private final CategorizationService categorizationService;
    private final BalanceService balanceService;
    private final TransactionOperations transactions;
    private final Clock clock;
    private final ReentrantLock running = new ReentrantLock(true);

    @Autowired
    public TransactionSyncServiceImpl(List<TransactionSource> sources,
                                      TransactionRepository transactionRepository,
                                      CategorizationService categorizationService,
                                      BalanceService balanceService,
                                      PlatformTransactionManager txManager) {
        this(sources, transactionRepository, categorizationService, balanceService,
                new TransactionTemplate(txManager), Clock.systemDefaultZone());
    }

    TransactionSyncServiceImpl(List<TransactionSource> sources,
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
    public SyncResultDto sync(SyncReason reason) {
        LocalDate today = LocalDate.now(clock);
        return sync(today.minusDays(reason.days()), today);
    }

    /** Both dates inclusive. Waits while another sync runs. */
    SyncResultDto sync(LocalDate from, LocalDate to) {
        if (!running.tryLock()) {
            log.info("Another sync is running; waiting for it to finish");
            running.lock();
        }
        try {
            return syncAllSources(from, to);
        } finally {
            running.unlock();
        }
    }

    private SyncResultDto syncAllSources(LocalDate from, LocalDate to) {
        int imported = 0;
        List<String> problems = new ArrayList<>();
        for (TransactionSource source : sources) {
            List<ImportedTransaction> fetched;
            try {
                SourceResult result = source.fetchTransactions(from, to);
                fetched = result.transactions();
                problems.addAll(result.problems());
            } catch (RuntimeException e) {
                // One failing source must not block the others; say so instead of reporting "up to date".
                log.error("Could not fetch transactions from source '{}'", source.name(), e);
                problems.add("Could not read transactions from " + source.name() + ". Try again later.");
                continue;
            }
            try {
                Integer stored = transactions.execute(status -> store(source.name(), fetched));
                imported += stored == null ? 0 : stored;
                log.info("Source '{}': {} fetched, {} new", source.name(), fetched.size(), stored);
            } catch (RuntimeException e) {
                // This source's batch is rolled back as a whole; the others keep what they stored.
                log.error("Could not save transactions from source '{}'", source.name(), e);
                problems.add("Could not save transactions from " + source.name() + ". Try again later.");
            }
        }
        balanceService.refreshBalances();
        log.info("Sync {} → {}: {} new transactions, {} problem(s)", from, to, imported, problems.size());
        return new SyncResultDto(imported, List.copyOf(problems));
    }

    /** Runs inside the per-source transaction. */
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
