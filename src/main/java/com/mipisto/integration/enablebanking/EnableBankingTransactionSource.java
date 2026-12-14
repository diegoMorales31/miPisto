package com.mipisto.integration.enablebanking;

import com.mipisto.dto.ImportedTransaction;
import com.mipisto.dto.SourceResult;
import com.mipisto.entity.BankAccount;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.integration.PsuContext;
import com.mipisto.integration.TransactionSource;
import com.mipisto.repository.BankAccountRepository;
import com.mipisto.repository.BankConnectionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Fetches transactions of every account with a still-valid bank connection. A failing account is
 * reported as a problem line instead of hiding the others; when the bank says the session is gone,
 * the connection is marked expired so the app asks the user to reconnect.
 */
@Component
@ConditionalOnProperty(prefix = "enablebanking", name = "app-id")
public class EnableBankingTransactionSource implements TransactionSource {

    private static final Logger log = LoggerFactory.getLogger(EnableBankingTransactionSource.class);

    private static final String EXPIRED_REASON = new BankConnectionException("", "EXPIRED_SESSION", null).userReason();

    private final EnableBankingClient client;
    private final BankAccountRepository accountRepository;
    private final BankConnectionRepository connectionRepository;
    private final Clock clock;

    public EnableBankingTransactionSource(EnableBankingClient client, BankAccountRepository accountRepository,
                                          BankConnectionRepository connectionRepository, Clock clock) {
        this.clock = clock;
        this.client = client;
        this.accountRepository = accountRepository;
        this.connectionRepository = connectionRepository;
    }

    @Override
    public String name() {
        return "enablebanking";
    }

    @Override
    public SourceResult fetchTransactions(LocalDate from, LocalDate to, PsuContext psu) {
        List<ImportedTransaction> result = new ArrayList<>();
        // One line per bank, even when several of its accounts fail for the same reason.
        Set<String> problems = new LinkedHashSet<>();
        Instant now = clock.instant();
        for (BankAccount account : accountRepository.findByConnectionStatusIn(
                List.of(ConnectionStatus.ACTIVE, ConnectionStatus.EXPIRED))) {
            // Access already ended (by the bank, or past its end date): no call, but keep saying so on every sync.
            if (!account.getConnection().isUsable(now)) {
                problems.add(account.getConnection().getAspspName() + ": " + EXPIRED_REASON);
                continue;
            }
            String accountKey = account.getIdentificationHash() != null ? account.getIdentificationHash() : account.getUid();
            try {
                BankConnection connection = account.getConnection();
                var transactions = client.getTransactions(account.getUid(), from, to,
                        connection.getAspspName(), connection.getAspspCountry(), psu);
                log.info("Enable Banking account {}: {} transactions received", account.getIbanMasked(), transactions.size());
                result.addAll(EnableBankingTransactionMapper.map(accountKey, transactions));
            } catch (BankConnectionException e) {
                log.error("Enable Banking account {}: {}", account.getIbanMasked(), e.getMessage());
                if (e.isSessionGone()) {
                    // Called with no transaction open: store it directly, and update the loaded copy so the
                    // bank's other accounts in this loop are skipped.
                    connectionRepository.markExpired(account.getConnection().getId());
                    account.getConnection().markExpired();
                }
                problems.add(account.getConnection().getAspspName() + ": " + e.userReason());
            }
        }
        return new SourceResult(result, List.copyOf(problems));
    }
}
