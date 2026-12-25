package com.mipisto.service.impl;

import com.mipisto.config.EnableBankingProperties;
import com.mipisto.dto.BankConnectionDto;
import com.mipisto.dto.enablebanking.AspspDto;
import com.mipisto.dto.enablebanking.AuthRequest;
import com.mipisto.dto.enablebanking.AuthResponse;
import com.mipisto.dto.enablebanking.SessionResponse;
import com.mipisto.entity.BankAccount;
import com.mipisto.entity.BankConnection;
import com.mipisto.entity.ConnectionStatus;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.exception.ResourceNotFoundException;
import com.mipisto.integration.enablebanking.EnableBankingClient;
import com.mipisto.repository.BankConnectionRepository;
import com.mipisto.service.BankConnectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.time.LocalDate;
import java.util.UUID;

@Service
@ConditionalOnProperty(prefix = "enablebanking", name = "app-id")
public class BankConnectionServiceImpl implements BankConnectionService {

    private static final Logger log = LoggerFactory.getLogger(BankConnectionServiceImpl.class);

    /** Connections shown on the Bank page: working ones, and ones the bank ended (so the user can reconnect). */
    static final List<ConnectionStatus> SHOWN_STATUSES = List.of(ConnectionStatus.ACTIVE, ConnectionStatus.EXPIRED);

    /** PSD2 upper limit for account access consent. */
    static final Duration MAX_CONSENT = Duration.ofDays(180);
    /** Ask for slightly less than the bank's maximum so the request is never rejected as too long. */
    private static final Duration CONSENT_MARGIN = Duration.ofHours(1);
    /** Used only if Enable Banking does not report the session's expiry. */
    private static final Duration FALLBACK_VALIDITY = Duration.ofDays(90);

    private final EnableBankingClient client;
    private final EnableBankingProperties properties;
    private final BankConnectionRepository connectionRepository;
    private final TransactionOperations transactions;
    private final Clock clock;

    public BankConnectionServiceImpl(EnableBankingClient client, EnableBankingProperties properties,
                                     BankConnectionRepository connectionRepository, TransactionOperations transactions,
                                     Clock clock) {
        this.client = client;
        this.properties = properties;
        this.connectionRepository = connectionRepository;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public List<AspspDto> availableBanks() {
        return client.getAspsps(properties.country()).stream()
                .filter(bank -> bank.supports(properties.psuType()))
                .sorted(Comparator.comparing(AspspDto::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** The bank is asked with no database transaction open: it can take seconds to answer. */
    @Override
    public String startConnection(String bankName) {
        AspspDto bank = availableBanks().stream()
                .filter(b -> b.name().equals(bankName))
                .findFirst()
                .orElseThrow(() -> new BankConnectionException("Unknown bank: " + bankName));

        Duration validity = MAX_CONSENT;
        if (bank.maximumConsentValidity() != null && bank.maximumConsentValidity() > 0) {
            Duration bankMax = Duration.ofSeconds(bank.maximumConsentValidity());
            validity = bankMax.compareTo(MAX_CONSENT) < 0 ? bankMax : MAX_CONSENT;
        }
        Instant validUntil = clock.instant().plus(validity).minus(CONSENT_MARGIN).truncatedTo(ChronoUnit.SECONDS);
        String state = UUID.randomUUID().toString();

        AuthResponse response = client.startAuthorization(new AuthRequest(
                new AuthRequest.Access(validUntil.toString()),
                new AuthRequest.Aspsp(bank.name(), bank.country()),
                state,
                properties.redirectUrl(),
                properties.psuType()));
        if (response == null || response.url() == null) {
            throw new BankConnectionException("Enable Banking did not return a login URL");
        }
        connectionRepository.save(new BankConnection(bank.name(), bank.country(), state));
        return response.url();
    }

    /** Bank calls run between two short transactions, never inside one. */
    @Override
    public int completeConnection(String code, String state, String error, String errorDescription) {
        pendingLogin(state);
        if (error != null || code == null || code.isBlank()) {
            markFailed(state);
            // Only the standard error code is used: the description is free text that arrives in the address.
            throw new BankConnectionException("access_denied".equals(error)
                    ? "The bank login was cancelled or refused. Start again when you are ready."
                    : "The bank login was not completed. Please start again.");
        }

        SessionResponse session;
        try {
            session = client.createSession(code);
        } catch (BankConnectionException e) {
            markFailed(state);
            throw e;
        }

        List<SessionResponse.Account> accounts = session.accounts() == null ? List.of() : session.accounts();
        // Checked before anything is replaced: an empty login must never switch off a working one.
        if (accounts.isEmpty()) {
            String bank = markFailed(state);
            closeSession(session.sessionId());
            throw new BankConnectionException(bank
                    + " did not share any account. Connect again and select the account(s) MiPisto should read.");
        }

        List<String> replacedSessions;
        try {
            replacedSessions = transactions.execute(status -> activate(state, session, accounts));
        } catch (RuntimeException e) {
            closeSession(session.sessionId());
            if (e instanceof BankConnectionException) {
                throw e;
            }
            throw new BankConnectionException("The bank login could not be saved. Please start again.", e);
        }
        // Only once the new login is stored: the old ones would otherwise stay authorised until they expire.
        if (replacedSessions != null) {
            replacedSessions.forEach(this::closeSession);
        }
        return accounts.size();
    }

    private BankConnection pendingLogin(String state) {
        return (state == null ? Optional.<BankConnection>empty() : connectionRepository.findByState(state))
                .filter(c -> c.getStatus() == ConnectionStatus.PENDING)
                .orElseThrow(() -> new BankConnectionException("This bank login is not valid any more. Please start again."));
    }

    /** @return the bank's name */
    private String markFailed(String state) {
        return transactions.execute(status -> {
            BankConnection connection = pendingLogin(state);
            connection.fail();
            return connection.getAspspName();
        });
    }

    /**
     * Makes the pending login the bank's current one. Runs inside a transaction.
     *
     * @return the sessions of the working logins it replaces, to be closed at the bank
     */
    private List<String> activate(String state, SessionResponse session, List<SessionResponse.Account> accounts) {
        BankConnection connection = pendingLogin(state);
        List<String> replacedSessions = new ArrayList<>();
        Map<String, LocalDate> lastSynced = new HashMap<>();
        // A new login replaces the previous one for the same bank, whether it was still active or had expired.
        for (BankConnection old : connectionRepository.findByStatusInAndAspspNameAndAspspCountry(
                SHOWN_STATUSES, connection.getAspspName(), connection.getAspspCountry())) {
            if (old.getStatus() == ConnectionStatus.ACTIVE) {
                replacedSessions.add(old.getSessionId());
            }
            for (BankAccount account : old.getAccounts()) {
                if (account.getIdentificationHash() != null && account.getLastSyncedOn() != null) {
                    lastSynced.merge(account.getIdentificationHash(), account.getLastSyncedOn(),
                            (a, b) -> a.isAfter(b) ? a : b);
                }
            }
            old.replace();
        }
        Instant validUntil = parseValidUntil(session);
        log.info("Bank login {} ({}): {} account(s) shared, access until {}",
                connection.getAspspName(), connection.getAspspCountry(), accounts.size(), validUntil);
        connection.activate(session.sessionId(), validUntil, clock.instant());
        for (SessionResponse.Account shared : accounts) {
            BankAccount account = new BankAccount(
                    shared.uid(),
                    shared.identificationHash(),
                    maskIban(shared.accountId() == null ? null : shared.accountId().iban()),
                    shared.name(),
                    shared.currency());
            account.continueFrom(lastSynced.get(shared.identificationHash()));
            connection.addAccount(account);
        }
        return replacedSessions;
    }

    /** No transaction around the bank call: the status is written by one direct update afterwards. */
    @Override
    public void disconnect(Long id) {
        BankConnection connection = connectionRepository.findById(id)
                .filter(c -> SHOWN_STATUSES.contains(c.getStatus()))
                .orElseThrow(() -> new ResourceNotFoundException("Bank connection", id));
        closeSession(connection.getSessionId());
        if (connectionRepository.markDisconnected(id) == 0) {
            throw new ResourceNotFoundException("Bank connection", id);
        }
        log.info("Bank {} disconnected by the user", connection.getAspspName());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankConnectionDto> findActive() {
        Instant now = clock.instant();
        return connectionRepository.findByStatusInOrderByCreatedAtDesc(SHOWN_STATUSES).stream()
                .map(c -> BankConnectionDto.from(c, now))
                .toList();
    }

    /** Best effort: a session that cannot be closed must not hide the user's real outcome. */
    private void closeSession(String sessionId) {
        if (sessionId == null) {
            return;
        }
        try {
            client.deleteSession(sessionId);
        } catch (BankConnectionException e) {
            log.warn("Could not close an Enable Banking session: {}", e.getMessage());
        }
    }

    private Instant parseValidUntil(SessionResponse session) {
        String value = session.access() == null ? null : session.access().validUntil();
        if (value != null) {
            try {
                return OffsetDateTime.parse(value).toInstant();
            } catch (DateTimeParseException ignored) {
                // fall through
            }
        }
        return clock.instant().plus(FALLBACK_VALIDITY);
    }

    /** "ES9121000418450200051332" → "ES91 **** 1332". */
    static String maskIban(String iban) {
        if (iban == null) {
            return null;
        }
        String compact = iban.replaceAll("\\s", "");
        if (compact.length() < 8) {
            return "****";
        }
        return compact.substring(0, 4) + " **** " + compact.substring(compact.length() - 4);
    }
}
