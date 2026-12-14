package com.mipisto.service.impl;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.SourceResult;
import com.mipisto.dto.SyncResultDto;
import com.mipisto.entity.Transaction;
import com.mipisto.integration.TransactionSource;
import com.mipisto.repository.TransactionRepository;
import com.mipisto.service.BalanceService;
import com.mipisto.service.CategorizationService;
import com.mipisto.service.TransactionSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class TransactionSyncServiceImpl implements TransactionSyncService {

    private static final Logger log = LoggerFactory.getLogger(TransactionSyncServiceImpl.class);

    private final List<TransactionSource> sources;
    private final TransactionRepository transactionRepository;
    private final CategorizationService categorizationService;
    private final BalanceService balanceService;

    public TransactionSyncServiceImpl(List<TransactionSource> sources,
                                      TransactionRepository transactionRepository,
                                      CategorizationService categorizationService,
                                      BalanceService balanceService) {
        this.sources = sources;
        this.transactionRepository = transactionRepository;
        this.categorizationService = categorizationService;
        this.balanceService = balanceService;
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
    @Transactional
    public SyncResultDto sync(LocalDate from, LocalDate to) {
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
            for (ImportedTransaction t : fetched) {
                if (transactionRepository.existsBySourceAndExternalId(source.name(), t.externalId())) {
                    continue;
                }
                Transaction transaction = new Transaction(source.name(), t.externalId(), t.bookingDate(),
                        t.amount(), t.currency(), t.description(), t.merchant());
                transaction.assignCategory(categorizationService.categorize(t.description(), t.merchant(), t.amount()));
                transactionRepository.save(transaction);
                imported++;
            }
            log.info("Source '{}': {} fetched", source.name(), fetched.size());
        }
        balanceService.refreshBalances();
        log.info("Sync {} → {}: {} new transactions, {} problem(s)", from, to, imported, problems.size());
        return new SyncResultDto(imported, List.copyOf(problems));
    }
}
