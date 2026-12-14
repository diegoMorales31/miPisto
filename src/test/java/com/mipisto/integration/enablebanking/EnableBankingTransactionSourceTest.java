package com.mipisto.integration.enablebanking;

import com.mipisto.dto.SourceResult;
import com.mipisto.entity.BankAccount;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.repository.BankAccountRepository;
import com.mipisto.repository.BankConnectionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnableBankingTransactionSourceTest {

    private final EnableBankingClient client = mock(EnableBankingClient.class);
    private final BankAccountRepository accounts = mock(BankAccountRepository.class);
    private final BankConnectionRepository connections = mock(BankConnectionRepository.class);
    private long nextId = 1;
    private static final Instant NOW = Instant.parse("2026-12-14T06:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Madrid"));
    private final LocalDate from = LocalDate.of(2026, 9, 14);
    private final LocalDate to = LocalDate.of(2026, 12, 13);

    private BankAccount account(String bank, String uid) {
        BankConnection c = new BankConnection(bank, "ES", "state-" + uid);
        ReflectionTestUtils.setField(c, "id", nextId++);
        c.activate("session-" + uid, Instant.parse("2027-06-08T10:17:13Z"), Instant.parse("2026-12-01T00:00:00Z"));
        BankAccount a = new BankAccount(uid, "hash-" + uid, "ES51 **** 4593", "Cuenta", "EUR");
        c.addAccount(a);
        return a;
    }

    @Test
    void expiredSessionMarksTheConnectionAndIsReportedWhileOtherBanksStillSync() {
        BankAccount santander = account("Banco Santander", "s-1");
        BankAccount other = account("Other Bank", "o-1");
        when(accounts.findByConnectionStatusIn(any()))
                .thenReturn(List.of(santander, other));
        when(client.getTransactions(eq("s-1"), eq(from), eq(to), any(), any(), any()))
                .thenThrow(new BankConnectionException("HTTP 401: ...", "EXPIRED_SESSION", null));
        when(client.getTransactions(eq("o-1"), eq(from), eq(to), any(), any(), any())).thenReturn(List.of());

        SourceResult result = new EnableBankingTransactionSource(client, accounts, connections, clock).fetchTransactions(from, to, null);

        assertThat(santander.getConnection().getStatus()).isEqualTo(ConnectionStatus.EXPIRED);
        assertThat(other.getConnection().getStatus()).isEqualTo(ConnectionStatus.ACTIVE);
        // Stored directly: the source runs with no transaction open, so changing the entity alone would be lost.
        verify(connections).markExpired(santander.getConnection().getId());
        verify(connections, never()).markExpired(other.getConnection().getId());
        assertThat(result.problems()).containsExactly(
                "Banco Santander: bank access has expired. Reconnect your bank to keep syncing.");
    }

    @Test
    void otherErrorsAreReportedButDoNotEndTheConnection() {
        BankAccount santander = account("Banco Santander", "s-1");
        when(accounts.findByConnectionStatusIn(any()))
                .thenReturn(List.of(santander));
        when(client.getTransactions(eq("s-1"), eq(from), eq(to), any(), any(), any()))
                .thenThrow(new BankConnectionException("HTTP 429", "ASPSP_RATE_LIMIT_EXCEEDED", null));

        SourceResult result = new EnableBankingTransactionSource(client, accounts, connections, clock).fetchTransactions(from, to, null);

        assertThat(santander.getConnection().getStatus()).isEqualTo(ConnectionStatus.ACTIVE);
        verify(connections, never()).markExpired(anyLong());
        assertThat(result.problems()).singleElement().asString().contains("limit of updates for today");
    }

    @Test
    void connectionsAlreadyExpiredAreReportedOnEverySyncWithoutCallingTheBank() {
        BankAccount endedByBank = account("Banco Santander", "s-1");
        endedByBank.getConnection().markExpired();
        BankAccount pastEndDate = account("Old Bank", "x-1");
        pastEndDate.getConnection().activate("session-x", Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2025-07-01T00:00:00Z"));
        when(accounts.findByConnectionStatusIn(any())).thenReturn(List.of(endedByBank, pastEndDate));

        SourceResult result = new EnableBankingTransactionSource(client, accounts, connections, clock).fetchTransactions(from, to, null);

        assertThat(result.problems()).containsExactly(
                "Banco Santander: bank access has expired. Reconnect your bank to keep syncing.",
                "Old Bank: bank access has expired. Reconnect your bank to keep syncing.");
        org.mockito.Mockito.verifyNoInteractions(client);
    }

    @Test
    void accessEndsExactlyAtItsEndTimeOnTheAppClock() {
        BankAccount endedASecondAgo = account("Banco Santander", "s-1");
        endedASecondAgo.getConnection().activate("s", NOW.minusSeconds(1), Instant.parse("2026-06-01T00:00:00Z"));
        BankAccount endsInASecond = account("Other Bank", "o-1");
        endsInASecond.getConnection().activate("o", NOW.plusSeconds(1), Instant.parse("2026-06-01T00:00:00Z"));
        when(accounts.findByConnectionStatusIn(any())).thenReturn(List.of(endedASecondAgo, endsInASecond));
        when(client.getTransactions(eq("o-1"), eq(from), eq(to), any(), any(), any())).thenReturn(List.of());

        SourceResult result = new EnableBankingTransactionSource(client, accounts, connections, clock).fetchTransactions(from, to, null);

        assertThat(result.problems()).containsExactly(
                "Banco Santander: bank access has expired. Reconnect your bank to keep syncing.");
        verify(client, never()).getTransactions(eq("s-1"), any(), any(), any(), any(), any());
        verify(client).getTransactions(eq("o-1"), eq(from), eq(to), eq("Other Bank"), eq("ES"), any());
    }
}
