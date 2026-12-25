package com.mipisto.service.impl;

import com.mipisto.config.EnableBankingProperties;
import com.mipisto.dto.enablebanking.AspspDto;
import com.mipisto.dto.enablebanking.AuthRequest;
import com.mipisto.dto.enablebanking.AuthResponse;
import com.mipisto.dto.enablebanking.SessionResponse;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.integration.enablebanking.EnableBankingClient;
import com.mipisto.repository.BankConnectionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionOperations;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BankConnectionServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-26T10:00:00Z");

    private final EnableBankingClient client = mock(EnableBankingClient.class);
    private final BankConnectionRepository repository = mock(BankConnectionRepository.class);
    private final EnableBankingProperties properties = new EnableBankingProperties("app", null,
            URI.create("https://api"), "https://localhost:8443/bank/callback", "ES", "personal");
    private BankConnectionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BankConnectionServiceImpl(client, properties, repository,
                TransactionOperations.withoutTransaction(), Clock.fixed(NOW, ZoneOffset.UTC));
        when(client.getAspsps("ES")).thenReturn(List.of(
                new AspspDto("Mock ASPSP", "ES", List.of("personal", "business"), 15552000L, false, null),
                new AspspDto("Business Only", "ES", List.of("business"), null, false, null)));
    }

    @Test
    void availableBanksKeepsOnlyPersonalOnes() {
        assertThat(service.availableBanks()).extracting(AspspDto::name).containsExactly("Mock ASPSP");
    }

    @Test
    void startConnectionRequestsConsentAndStoresPendingState() {
        when(client.startAuthorization(any())).thenReturn(new AuthResponse("https://bank/login", "auth-1"));

        String url = service.startConnection("Mock ASPSP");

        assertThat(url).isEqualTo("https://bank/login");
        ArgumentCaptor<AuthRequest> request = ArgumentCaptor.forClass(AuthRequest.class);
        verify(client).startAuthorization(request.capture());
        assertThat(request.getValue().aspsp()).isEqualTo(new AuthRequest.Aspsp("Mock ASPSP", "ES"));
        assertThat(request.getValue().psuType()).isEqualTo("personal");
        assertThat(request.getValue().redirectUrl()).isEqualTo("https://localhost:8443/bank/callback");
        // 180 days minus the 1 hour margin
        assertThat(request.getValue().access().validUntil()).isEqualTo("2027-05-25T09:00:00Z");

        ArgumentCaptor<BankConnection> saved = ArgumentCaptor.forClass(BankConnection.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getState()).isEqualTo(request.getValue().state());
        assertThat(saved.getValue().getStatus()).isEqualTo(ConnectionStatus.PENDING);
    }

    @Test
    void unknownBankIsRejected() {
        assertThatThrownBy(() -> service.startConnection("Nope")).isInstanceOf(BankConnectionException.class);
        verify(client, never()).startAuthorization(any());
    }

    @Test
    void callbackWithUnknownStateIsRejected() {
        when(repository.findByState("forged")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.completeConnection("code", "forged", null, null))
                .isInstanceOf(BankConnectionException.class);
        verify(client, never()).createSession(any());
    }

    @Test
    void callbackWithBankErrorMarksConnectionFailed() {
        BankConnection pending = new BankConnection("Mock ASPSP", "ES", "s1");
        when(repository.findByState("s1")).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> service.completeConnection(null, "s1", "access_denied", "Text from the address"))
                .hasMessage("The bank login was cancelled or refused. Start again when you are ready.");
        assertThat(pending.getStatus()).isEqualTo(ConnectionStatus.FAILED);
    }

    @Test
    void successfulCallbackActivatesStoresMaskedAccountsAndReplacesOldConnection() {
        BankConnection pending = new BankConnection("Mock ASPSP", "ES", "s1");
        BankConnection old = new BankConnection("Mock ASPSP", "ES", "s0");
        old.activate("old-session", NOW.plusSeconds(3600), Instant.parse("2026-12-01T00:00:00Z"));
        when(repository.findByState("s1")).thenReturn(Optional.of(pending));
        when(repository.findByStatusInAndAspspNameAndAspspCountry(BankConnectionServiceImpl.SHOWN_STATUSES, "Mock ASPSP", "ES"))
                .thenReturn(List.of(old));
        when(client.createSession("code")).thenReturn(new SessionResponse("session-1",
                List.of(new SessionResponse.Account("u-1", new SessionResponse.AccountId("ES9121000418450200051332"),
                        "Cuenta", "EUR", "h-1")),
                new SessionResponse.Access("2027-05-24T10:00:00.000000+00:00")));

        int accounts = service.completeConnection("code", "s1", null, null);

        assertThat(accounts).isEqualTo(1);
        assertThat(pending.getStatus()).isEqualTo(ConnectionStatus.ACTIVE);
        assertThat(pending.getSessionId()).isEqualTo("session-1");
        assertThat(pending.getValidUntil()).isEqualTo(Instant.parse("2027-05-24T10:00:00Z"));
        assertThat(pending.getAccounts()).singleElement().satisfies(a -> {
            assertThat(a.getIbanMasked()).isEqualTo("ES91 **** 1332");
            assertThat(a.getIdentificationHash()).isEqualTo("h-1");
        });
        assertThat(old.getStatus()).isEqualTo(ConnectionStatus.REPLACED);
    }

    /** A pending login to "Mock ASPSP" whose session shares {@code accounts}, plus a working older login. */
    private BankConnection[] loginSharing(List<SessionResponse.Account> accounts) {
        BankConnection pending = new BankConnection("Mock ASPSP", "ES", "s1");
        BankConnection working = new BankConnection("Mock ASPSP", "ES", "s0");
        working.activate("old-session", NOW.plusSeconds(3600), Instant.parse("2026-11-01T00:00:00Z"));
        when(repository.findByState("s1")).thenReturn(Optional.of(pending));
        when(repository.findByStatusInAndAspspNameAndAspspCountry(BankConnectionServiceImpl.SHOWN_STATUSES, "Mock ASPSP", "ES"))
                .thenReturn(List.of(working));
        when(client.createSession("code")).thenReturn(new SessionResponse("empty-session", accounts,
                new SessionResponse.Access("2027-02-24T10:00:00.000000+00:00")));
        return new BankConnection[] {pending, working};
    }

    @Test
    void aLoginThatSharesNoAccountFailsAndLeavesTheWorkingConnectionAlone() {
        BankConnection[] c = loginSharing(List.of());

        assertThatThrownBy(() -> service.completeConnection("code", "s1", null, null))
                .isInstanceOf(BankConnectionException.class)
                .hasMessage("Mock ASPSP did not share any account. Connect again and select the account(s) MiPisto should read.");
        assertThat(c[0].getStatus()).isEqualTo(ConnectionStatus.FAILED);
        assertThat(c[0].getAccounts()).isEmpty();
        assertThat(c[1].getStatus()).isEqualTo(ConnectionStatus.ACTIVE);
        verify(client).deleteSession("empty-session");
    }

    @Test
    void aMissingAccountListIsTreatedAsNoAccount() {
        BankConnection[] c = loginSharing(null);

        assertThatThrownBy(() -> service.completeConnection("code", "s1", null, null))
                .hasMessageContaining("did not share any account");
        assertThat(c[0].getStatus()).isEqualTo(ConnectionStatus.FAILED);
        assertThat(c[1].getStatus()).isEqualTo(ConnectionStatus.ACTIVE);
    }

    @Test
    void whenTheEmptySessionCannotBeClosedTheUserStillGetsTheRealReason() {
        BankConnection[] c = loginSharing(List.of());
        doThrow(new BankConnectionException("HTTP 500")).when(client).deleteSession("empty-session");

        assertThatThrownBy(() -> service.completeConnection("code", "s1", null, null))
                .hasMessageContaining("did not share any account");
        assertThat(c[0].getStatus()).isEqualTo(ConnectionStatus.FAILED);
    }

    private BankConnection shown(long id, ConnectionStatus status) {
        BankConnection c = new BankConnection("Trade Republic", "ES", "state-" + id);
        c.activate("session-" + id, NOW.plusSeconds(86_400), Instant.parse("2026-11-01T00:00:00Z"));
        if (status == ConnectionStatus.EXPIRED) {
            c.markExpired();
        } else if (status == ConnectionStatus.REPLACED) {
            c.replace();
        }
        when(repository.findById(id)).thenReturn(Optional.of(c));
        when(repository.markDisconnected(id)).thenReturn(1);
        return c;
    }

    @Test
    void disconnectClosesTheSessionAtTheBankAndMarksTheConnection() {
        shown(3L, ConnectionStatus.ACTIVE);

        service.disconnect(3L);

        verify(client).deleteSession("session-3");
        verify(repository).markDisconnected(3L);
    }

    @Test
    void aConnectionTheBankAlreadyEndedCanBeDisconnectedToo() {
        shown(4L, ConnectionStatus.EXPIRED);

        service.disconnect(4L);

        verify(repository).markDisconnected(4L);
    }

    @Test
    void disconnectStillHappensWhenTheBankCannotBeReached() {
        shown(3L, ConnectionStatus.ACTIVE);
        doThrow(new BankConnectionException("HTTP 503")).when(client).deleteSession("session-3");

        service.disconnect(3L);

        verify(repository).markDisconnected(3L);
    }

    @Test
    void onlyConnectionsShownOnTheBankPageCanBeDisconnected() {
        shown(5L, ConnectionStatus.REPLACED);
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.disconnect(5L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.disconnect(99L)).isInstanceOf(ResourceNotFoundException.class);
        verify(client, never()).deleteSession(any());
        verify(repository, never()).markDisconnected(any());
    }
}
