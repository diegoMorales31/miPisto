package com.mipisto.integration.enablebanking;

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

    /** The furthest back a sync reads; banks commonly give no more without a new login. */
    static final int MAX_DAYS = 90;
    /** Days read again before the last sync, because banks book some transactions late. */
    static final int OVERLAP_DAYS = 10;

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
        List<SourceResult.Batch> batches = new ArrayList<>();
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
                var transactions = client.getTransactions(account.getUid(), startDate(account, from, to), to,
                        connection.getAspspName(), connection.getAspspCountry(), psu);
                log.info("Enable Banking account {}: {} transactions received", account.getIbanMasked(), transactions.size());
                var mapped = EnableBankingTransactionMapper.map(accountKey, transactions);
                if (mapped.unreadable() > 0) {
                    log.warn("Enable Banking account {}: {} unreadable transaction(s) skipped",
                            account.getIbanMasked(), mapped.unreadable());
                    problems.add(connection.getAspspName() + ": " + SourceResult.skippedMessage(mapped.unreadable()));
                }
                LocalDate oldest = to.minusDays(MAX_DAYS);
                if (account.getLastSyncedOn() != null && account.getLastSyncedOn().isBefore(oldest)) {
                    problems.add(connection.getAspspName() + ": transactions between " + account.getLastSyncedOn()
                            + " and " + oldest + " may be missing, because the last sync was too long ago.");
                }
                batches.add(new SourceResult.Batch(account.getId(), connection.getAspspName(), mapped.transactions()));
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
        return new SourceResult(batches, List.copyOf(problems));
    }

    @Override
    public void stored(SourceResult.Batch batch, LocalDate to) {
        accountRepository.markSynced(batch.accountId(), to);
    }

    /** {@code from}, or earlier when the account was last read before that; never beyond {@link #MAX_DAYS}. */
    private static LocalDate startDate(BankAccount account, LocalDate from, LocalDate to) {
        LocalDate oldest = to.minusDays(MAX_DAYS);
        LocalDate needed = account.getLastSyncedOn() == null ? oldest : account.getLastSyncedOn().minusDays(OVERLAP_DAYS);
        LocalDate start = needed.isBefore(from) ? needed : from;
        return start.isBefore(oldest) ? oldest : start;
    }
}
