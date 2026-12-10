package com.myxpends.integration.enablebanking;

import com.myxpends.dto.ImportedTransaction;
import com.myxpends.entity.BankAccount;
import com.myxpends.entity.ConnectionStatus;
import com.myxpends.exception.BankConnectionException;
import com.myxpends.integration.TransactionSource;
import com.myxpends.repository.BankAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Fetches transactions of every account with a still-valid bank connection. */
@Component
@ConditionalOnProperty(prefix = "enablebanking", name = "app-id")
public class EnableBankingTransactionSource implements TransactionSource {

    private static final Logger log = LoggerFactory.getLogger(EnableBankingTransactionSource.class);

    private final EnableBankingClient client;
    private final BankAccountRepository accountRepository;

    public EnableBankingTransactionSource(EnableBankingClient client, BankAccountRepository accountRepository) {
        this.client = client;
        this.accountRepository = accountRepository;
    }

    @Override
    public String name() {
        return "enablebanking";
    }

    @Override
    public List<ImportedTransaction> fetchTransactions(LocalDate from, LocalDate to) {
        List<ImportedTransaction> result = new ArrayList<>();
        List<BankAccount> accounts = accountRepository
                .findByConnectionStatusAndConnectionValidUntilAfter(ConnectionStatus.ACTIVE, Instant.now());
        List<BankConnectionException> failures = new ArrayList<>();
        for (BankAccount account : accounts) {
            String accountKey = account.getIdentificationHash() != null ? account.getIdentificationHash() : account.getUid();
            try {
                var transactions = client.getTransactions(account.getUid(), from, to);
                log.info("Enable Banking account {}: {} transactions received", account.getIbanMasked(), transactions.size());
                result.addAll(EnableBankingTransactionMapper.map(accountKey, transactions));
            } catch (BankConnectionException e) {
                // One failing account must not hide the others.
                log.error("Enable Banking account {}: {}", account.getIbanMasked(), e.getMessage());
                failures.add(e);
            }
        }
        if (!failures.isEmpty() && failures.size() == accounts.size()) {
            throw failures.getFirst();
        }
        return result;
    }
}
