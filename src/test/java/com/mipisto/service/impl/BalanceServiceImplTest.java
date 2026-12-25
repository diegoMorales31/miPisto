package com.mipisto.service.impl;

import com.mipisto.dto.BalanceSummaryDto;
import com.mipisto.dto.enablebanking.ApiBalance;
import com.mipisto.dto.enablebanking.ApiTransaction.Amount;
import com.mipisto.entity.BankAccount;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.integration.enablebanking.EnableBankingClient;
import com.mipisto.repository.BankAccountRepository;
import com.mipisto.repository.BankConnectionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
    @Mock
    private BankConnectionRepository connectionRepository;

    private static final Instant NOW = Instant.parse("2026-12-14T06:00:00Z");

    private BalanceServiceImpl service() {
        return new BalanceServiceImpl(clientProvider, accountRepository, connectionRepository,
                TransactionOperations.withoutTransaction(), Clock.fixed(NOW, ZoneId.of("Europe/Madrid")));
    }

    private static <T> T withId(T entity, long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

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
        BankAccount ok = withId(new BankAccount("uid-1", "h1", "ES12 **** 0001", "Cuenta", "EUR"), 1);
        BankAccount failing = withId(new BankAccount("uid-2", "h2", "ES12 **** 0002", "Ahorro", "EUR"), 2);
        BankConnection connection = withId(new BankConnection("Banco Santander", "ES", "s1"), 7);
        connection.addAccount(ok);
        connection.addAccount(failing);
        when(clientProvider.getIfAvailable()).thenReturn(client);
        when(accountRepository.findByConnectionStatusAndConnectionValidUntilAfter(eq(ConnectionStatus.ACTIVE), any()))
                .thenReturn(List.of(ok, failing));
        when(client.getBalances(eq("uid-1"), any(), any(), any())).thenReturn(List.of(balance("CLBD", "1234.56"), balance("CLAV", "1200.00")));
        when(client.getBalances(eq("uid-2"), any(), any(), any())).thenThrow(new BankConnectionException("HTTP 429", null));

        assertThat(service().refreshBalances(null)).containsExactly(
                "Banco Santander: the bank could not be reached. Try again later.");
        verify(accountRepository).updateBalance(1L, new BigDecimal("1200.00"), "EUR", NOW);
        verify(accountRepository, never()).updateBalance(eq(2L), any(), any(), any());
        verify(connectionRepository, never()).markExpired(anyLong());
    }

    @Test
    void refreshDoesNothingWhenEnableBankingIsNotConfigured() {
        when(clientProvider.getIfAvailable()).thenReturn(null);
        assertThat(service().refreshBalances(null)).isEmpty();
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
        active.activate("sid", Instant.parse("2027-06-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z"));
        active.addAccount(a);
        active.addAccount(b);
        active.addAccount(c);
        when(accountRepository.findByBalanceIsNotNullAndConnectionStatusInOrderByNameAsc(any())).thenReturn(List.of(b, a, c));

        BalanceSummaryDto summary = service().getSummary();

        assertThat(summary.totals().get("EUR")).isEqualByComparingTo("120.75");
        assertThat(summary.totals().get("GBP")).isEqualByComparingTo("10.00");
        assertThat(summary.accounts()).hasSize(3);
        assertThat(summary.updatedAt()).isEqualTo(Instant.parse("2026-12-09T07:00:00Z"));
        assertThat(summary.accessExpired()).isFalse();
    }

    @Test
    void summaryOnlyCountsCurrentConnectionsAndFlagsExpiredAccess() {
        BankConnection expired = new BankConnection("Banco Santander", "ES", "s1");
        expired.activate("sid", Instant.parse("2027-06-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z"));
        BankAccount a = new BankAccount("u1", null, "ES ****1", "Cuenta", "EUR");
        expired.addAccount(a);
        a.updateBalance(new BigDecimal("500"), "EUR", Instant.parse("2026-12-10T07:00:00Z"));
        expired.markExpired();
        ArgumentCaptor<java.util.Collection<ConnectionStatus>> statuses = ArgumentCaptor.captor();
        when(accountRepository.findByBalanceIsNotNullAndConnectionStatusInOrderByNameAsc(statuses.capture())).thenReturn(List.of(a));

        BalanceSummaryDto summary = service().getSummary();

        assertThat(statuses.getValue()).containsExactlyInAnyOrder(ConnectionStatus.ACTIVE, ConnectionStatus.EXPIRED);
        assertThat(summary.accessExpired()).isTrue();
        assertThat(summary.totals().get("EUR")).isEqualByComparingTo("500");
    }

    @Test
    void anExpiredSessionMarksTheConnectionExpired() {
        BankConnection connection = withId(new BankConnection("Banco Santander", "ES", "s1"), 7);
        connection.activate("sid", Instant.parse("2027-06-01T00:00:00Z"), Instant.parse("2026-12-01T00:00:00Z"));
        BankAccount account = withId(new BankAccount("uid-1", "h1", "ES12 **** 0001", "Cuenta", "EUR"), 1);
        connection.addAccount(account);
        when(clientProvider.getIfAvailable()).thenReturn(client);
        when(accountRepository.findByConnectionStatusAndConnectionValidUntilAfter(eq(ConnectionStatus.ACTIVE), any()))
                .thenReturn(List.of(account));
        when(client.getBalances(eq("uid-1"), any(), any(), any())).thenThrow(new BankConnectionException("HTTP 401", "EXPIRED_SESSION", null));

        assertThat(service().refreshBalances(null)).containsExactly(
                "Banco Santander: bank access has expired. Reconnect your bank to keep syncing.");
        verify(connectionRepository).markExpired(7L);
    }
}
