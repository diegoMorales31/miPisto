package com.mipisto.service.impl;

import com.mipisto.dto.BalanceSummaryDto;
import com.mipisto.dto.BalanceSummaryDto.AccountBalance;
import com.mipisto.dto.enablebanking.ApiBalance;
import com.mipisto.entity.BankAccount;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.integration.PsuContext;
import com.mipisto.integration.enablebanking.EnableBankingClient;
import com.mipisto.repository.BankAccountRepository;
import com.mipisto.repository.BankConnectionRepository;
import com.mipisto.service.BalanceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.TreeMap;

@Service
public class BalanceServiceImpl implements BalanceService {

    private static final Logger log = LoggerFactory.getLogger(BalanceServiceImpl.class);

    /** Preferred balance types, best first: available before booked, closing before interim. */
    static final List<String> PREFERRED_TYPES = List.of("CLAV", "ITAV", "CLBD", "ITBD", "XPCD", "OPAV", "OPBD");

    /** Absent when enablebanking.app-id is not set. */
    private final ObjectProvider<EnableBankingClient> client;
    private final BankAccountRepository accountRepository;
    private final BankConnectionRepository connectionRepository;
    private final TransactionOperations transactions;
    private final Clock clock;

    public BalanceServiceImpl(ObjectProvider<EnableBankingClient> client, BankAccountRepository accountRepository,
                              BankConnectionRepository connectionRepository, TransactionOperations transactions,
                              Clock clock) {
        this.client = client;
        this.accountRepository = accountRepository;
        this.connectionRepository = connectionRepository;
        this.transactions = transactions;
        this.clock = clock;
    }

    private record FetchedBalance(Long accountId, BigDecimal amount, String currency) {
    }

    /**
     * Asks the bank first, with no database transaction open (each call can take seconds), then stores
     * everything in one short transaction.
     */
    @Override
    public List<String> refreshBalances(PsuContext psu) {
        EnableBankingClient api = client.getIfAvailable();
        if (api == null) {
            return List.of();
        }
        Instant now = clock.instant();
        List<FetchedBalance> fetched = new ArrayList<>();
        Set<Long> expiredConnections = new LinkedHashSet<>();
        Set<String> problems = new LinkedHashSet<>();
        for (BankAccount account : accountRepository
                .findByConnectionStatusAndConnectionValidUntilAfter(ConnectionStatus.ACTIVE, now)) {
            try {
                Optional<ApiBalance> best = pickBalance(api.getBalances(account.getUid(),
                        account.getConnection().getAspspName(), account.getConnection().getAspspCountry(), psu));
                if (best.isEmpty()) {
                    log.warn("Enable Banking account {}: no usable balance returned", account.getIbanMasked());
                    problems.add(unreadable(account));
                    continue;
                }
                ApiBalance balance = best.get();
                fetched.add(new FetchedBalance(account.getId(), new BigDecimal(balance.balanceAmount().amount()),
                        balance.balanceAmount().currency()));
            } catch (BankConnectionException e) {
                // Keep the last known balance; one failing account must not hide the others.
                log.error("Enable Banking account {}: could not refresh balance: {}",
                        account.getIbanMasked(), e.getMessage());
                problems.add(account.getConnection().getAspspName() + ": " + e.userReason());
                if (e.isSessionGone()) {
                    expiredConnections.add(account.getConnection().getId());
                }
            } catch (NumberFormatException e) {
                log.error("Enable Banking account {}: unreadable balance: {}", account.getIbanMasked(), e.getMessage());
                problems.add(unreadable(account));
            }
        }
        transactions.executeWithoutResult(status -> {
            fetched.forEach(b -> accountRepository.updateBalance(b.accountId(), b.amount(), b.currency(), now));
            expiredConnections.forEach(connectionRepository::markExpired);
        });
        return List.copyOf(problems);
    }

    private static String unreadable(BankAccount account) {
        return account.getConnection().getAspspName() + ": the balance could not be read, so the last known one is kept.";
    }

    @Override
    @Transactional(readOnly = true)
    public BalanceSummaryDto getSummary() {
        Map<String, BigDecimal> totals = new TreeMap<>();
        List<AccountBalance> rows = new ArrayList<>();
        Instant oldest = null;
        boolean accessExpired = false;
        for (BankAccount account : accountRepository.findByBalanceIsNotNullAndConnectionStatusInOrderByNameAsc(
                List.of(ConnectionStatus.ACTIVE, ConnectionStatus.EXPIRED))) {
            accessExpired |= account.getConnection().getStatus() == ConnectionStatus.EXPIRED;
            rows.add(new AccountBalance(account.getName(), account.getIbanMasked(),
                    account.getBalance(), account.getBalanceCurrency()));
            totals.merge(account.getBalanceCurrency(), account.getBalance(), BigDecimal::add);
            if (oldest == null || account.getBalanceUpdatedAt().isBefore(oldest)) {
                oldest = account.getBalanceUpdatedAt();
            }
        }
        return new BalanceSummaryDto(totals, rows, oldest, accessExpired);
    }

    /** The most useful balance in the list: by {@link #PREFERRED_TYPES}, else the first one with an amount. */
    static Optional<ApiBalance> pickBalance(List<ApiBalance> balances) {
        List<ApiBalance> usable = balances.stream()
                .filter(Objects::nonNull)
                .filter(b -> b.balanceAmount() != null && b.balanceAmount().amount() != null)
                .toList();
        return usable.stream()
                .min(Comparator.comparingInt(b -> {
                    int rank = PREFERRED_TYPES.indexOf(b.balanceType());
                    return rank < 0 ? PREFERRED_TYPES.size() : rank;
                }));
    }
}
