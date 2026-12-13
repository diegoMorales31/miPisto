package com.myxpends.service.impl;

import com.myxpends.dto.BalanceSummaryDto;
import com.myxpends.dto.enablebanking.ApiBalance;
import com.myxpends.dto.enablebanking.ApiTransaction.Amount;
import com.myxpends.entity.BankAccount;
import com.myxpends.entity.BankConnection;
import com.myxpends.entity.ConnectionStatus;
import com.myxpends.exception.BankConnectionException;
import com.myxpends.integration.enablebanking.EnableBankingClient;
import com.myxpends.repository.BankAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BalanceServiceImplTest {

    @Mock
    private ObjectProvider<EnableBankingClient> clientProvider;
    @Mock
    private EnableBankingClient client;
    @Mock
    private BankAccountRepository accountRepository;

    private static ApiBalance balance(String type, String amount) {
        return new ApiBalance(type, new Amount(amount, "EUR"), type);
    }

    @Test
    void picksAvailableBalanceOverBooked() {
        var picked = BalanceServiceImpl.pickBalance(List.of(
                balance("CLBD", "100.00"), balance("ITAV", "90.00"), balance("CLAV", "80.00")));
        assertThat(picked).map(ApiBalance::balanceType).contains("CLAV");
    }

    @Test
    void fallsBackToFirstUsableBalanceWhenTypeIsUnknown() {
        var picked = BalanceServiceImpl.pickBalance(List.of(
                new ApiBalance("x", null, "CLAV"), balance("ABCD", "5.00"), balance("WXYZ", "6.00")));
        assertThat(picked).map(ApiBalance::balanceType).contains("ABCD");
    }

    @Test
    void refreshStoresBalanceAndKeepsOldOneWhenBankFails() {
        BankAccount ok = new BankAccount("uid-1", "h1", "ES12 **** 0001", "Cuenta", "EUR");
        BankAccount failing = new BankAccount("uid-2", "h2", "ES12 **** 0002", "Ahorro", "EUR");
        failing.updateBalance(new BigDecimal("50.00"), "EUR", Instant.parse("2026-12-01T07:00:00Z"));
        when(clientProvider.getIfAvailable()).thenReturn(client);
        when(accountRepository.findByConnectionStatusAndConnectionValidUntilAfter(eq(ConnectionStatus.ACTIVE), any()))
                .thenReturn(List.of(ok, failing));
        when(client.getBalances("uid-1")).thenReturn(List.of(balance("CLBD", "1234.56"), balance("CLAV", "1200.00")));
        when(client.getBalances("uid-2")).thenThrow(new BankConnectionException("HTTP 429", null));

        BalanceServiceImpl service = new BalanceServiceImpl(clientProvider, accountRepository);

        assertThat(service.refreshBalances()).isEqualTo(1);
        assertThat(ok.getBalance()).isEqualByComparingTo("1200.00");
        assertThat(failing.getBalance()).isEqualByComparingTo("50.00");
    }

    @Test
    void refreshDoesNothingWhenEnableBankingIsNotConfigured() {
        when(clientProvider.getIfAvailable()).thenReturn(null);
        assertThat(new BalanceServiceImpl(clientProvider, accountRepository).refreshBalances()).isZero();
        verifyNoInteractions(accountRepository);
    }

    @Test
    void summaryAddsUpPerCurrencyAndReportsOldestUpdate() {
        BankAccount a = new BankAccount("u1", null, "ES ****1", "Cuenta", "EUR");
        BankAccount b = new BankAccount("u2", null, "ES ****2", "Ahorro", "EUR");
        BankAccount c = new BankAccount("u3", null, "GB ****3", "Pounds", "GBP");
        a.updateBalance(new BigDecimal("100.50"), "EUR", Instant.parse("2026-12-10T07:00:00Z"));
        b.updateBalance(new BigDecimal("20.25"), "EUR", Instant.parse("2026-12-09T07:00:00Z"));
        c.updateBalance(new BigDecimal("10.00"), "GBP", Instant.parse("2026-12-10T07:00:00Z"));
        BankConnection active = new BankConnection("Bank", "ES", "s1");
        active.activate("sid", Instant.parse("2027-06-01T00:00:00Z"));
        active.addAccount(a);
        active.addAccount(b);
        active.addAccount(c);
        when(accountRepository.findByBalanceIsNotNullAndConnectionStatusInOrderByNameAsc(any())).thenReturn(List.of(b, a, c));

        BalanceSummaryDto summary = new BalanceServiceImpl(clientProvider, accountRepository).getSummary();

        assertThat(summary.totals().get("EUR")).isEqualByComparingTo("120.75");
        assertThat(summary.totals().get("GBP")).isEqualByComparingTo("10.00");
        assertThat(summary.accounts()).hasSize(3);
        assertThat(summary.updatedAt()).isEqualTo(Instant.parse("2026-12-09T07:00:00Z"));
        assertThat(summary.accessExpired()).isFalse();
    }

    @Test
    void summaryOnlyCountsCurrentConnectionsAndFlagsExpiredAccess() {
        BankConnection expired = new BankConnection("Banco Santander", "ES", "s1");
        expired.activate("sid", Instant.parse("2027-06-01T00:00:00Z"));
        BankAccount a = new BankAccount("u1", null, "ES ****1", "Cuenta", "EUR");
        expired.addAccount(a);
        a.updateBalance(new BigDecimal("500"), "EUR", Instant.parse("2026-12-10T07:00:00Z"));
        expired.markExpired();
        ArgumentCaptor<java.util.Collection<ConnectionStatus>> statuses = ArgumentCaptor.captor();
        when(accountRepository.findByBalanceIsNotNullAndConnectionStatusInOrderByNameAsc(statuses.capture())).thenReturn(List.of(a));

        BalanceSummaryDto summary = new BalanceServiceImpl(clientProvider, accountRepository).getSummary();

        assertThat(statuses.getValue()).containsExactlyInAnyOrder(ConnectionStatus.ACTIVE, ConnectionStatus.EXPIRED);
        assertThat(summary.accessExpired()).isTrue();
        assertThat(summary.totals().get("EUR")).isEqualByComparingTo("500");
    }

    @Test
    void anExpiredSessionMarksTheConnectionExpired() {
        BankConnection connection = new BankConnection("Banco Santander", "ES", "s1");
        connection.activate("sid", Instant.parse("2027-06-01T00:00:00Z"));
        BankAccount account = new BankAccount("uid-1", "h1", "ES12 **** 0001", "Cuenta", "EUR");
        connection.addAccount(account);
        when(clientProvider.getIfAvailable()).thenReturn(client);
        when(accountRepository.findByConnectionStatusAndConnectionValidUntilAfter(eq(ConnectionStatus.ACTIVE), any()))
                .thenReturn(List.of(account));
        when(client.getBalances("uid-1")).thenThrow(new BankConnectionException("HTTP 401", "EXPIRED_SESSION", null));

        assertThat(new BalanceServiceImpl(clientProvider, accountRepository).refreshBalances()).isZero();
        assertThat(connection.getStatus()).isEqualTo(ConnectionStatus.EXPIRED);
    }
}
