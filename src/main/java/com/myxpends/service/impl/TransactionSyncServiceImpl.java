package com.myxpends.service.impl;

import com.myxpends.dto.ImportedTransaction;
import com.myxpends.entity.Transaction;
import com.myxpends.integration.TransactionSource;
import com.myxpends.repository.TransactionRepository;
import com.myxpends.service.BalanceService;
import com.myxpends.service.CategorizationService;
import com.myxpends.service.TransactionSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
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

    @Override
    @Transactional
    public int sync(LocalDate from, LocalDate to) {
        int imported = 0;
        for (TransactionSource source : sources) {
            List<ImportedTransaction> fetched;
            try {
                fetched = source.fetchTransactions(from, to);
            } catch (RuntimeException e) {
                // One failing bank must not block the others.
                log.error("Could not fetch transactions from source '{}'", source.name(), e);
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
        log.info("Sync {} → {}: {} new transactions", from, to, imported);
        return imported;
    }
}
