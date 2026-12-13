package com.myxpends.service.impl;

import com.myxpends.dto.BalanceSummaryDto;
import com.myxpends.dto.BalanceSummaryDto.AccountBalance;
import com.myxpends.dto.enablebanking.ApiBalance;
import com.myxpends.entity.BankAccount;
import com.myxpends.entity.ConnectionStatus;
import com.myxpends.exception.BankConnectionException;
import com.myxpends.integration.enablebanking.EnableBankingClient;
import com.myxpends.repository.BankAccountRepository;
import com.myxpends.service.BalanceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

@Service
public class BalanceServiceImpl implements BalanceService {

    private static final Logger log = LoggerFactory.getLogger(BalanceServiceImpl.class);

    /** Preferred balance types, best first: available before booked, closing before interim. */
    static final List<String> PREFERRED_TYPES = List.of("CLAV", "ITAV", "CLBD", "ITBD", "XPCD", "OPAV", "OPBD");

    /** Absent when enablebanking.app-id is not set. */
    private final ObjectProvider<EnableBankingClient> client;
    private final BankAccountRepository accountRepository;

    public BalanceServiceImpl(ObjectProvider<EnableBankingClient> client, BankAccountRepository accountRepository) {
        this.client = client;
        this.accountRepository = accountRepository;
    }

    @Override
    @Transactional
    public int refreshBalances() {
        EnableBankingClient api = client.getIfAvailable();
        if (api == null) {
            return 0;
        }
        int updated = 0;
        Instant now = Instant.now();
        for (BankAccount account : accountRepository
                .findByConnectionStatusAndConnectionValidUntilAfter(ConnectionStatus.ACTIVE, now)) {
            try {
                Optional<ApiBalance> best = pickBalance(api.getBalances(account.getUid()));
                if (best.isEmpty()) {
                    log.warn("Enable Banking account {}: no usable balance returned", account.getIbanMasked());
                    continue;
                }
                ApiBalance balance = best.get();
                account.updateBalance(new BigDecimal(balance.balanceAmount().amount()),
                        balance.balanceAmount().currency(), now);
                updated++;
            } catch (BankConnectionException e) {
                // Keep the last known balance; one failing account must not hide the others.
                log.error("Enable Banking account {}: could not refresh balance: {}",
                        account.getIbanMasked(), e.getMessage());
                if (e.isSessionGone()) {
                    account.getConnection().markExpired();
                }
            } catch (NumberFormatException e) {
                log.error("Enable Banking account {}: unreadable balance: {}", account.getIbanMasked(), e.getMessage());
            }
        }
        return updated;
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
