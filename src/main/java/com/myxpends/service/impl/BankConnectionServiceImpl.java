package com.myxpends.service.impl;

import com.myxpends.config.EnableBankingProperties;
import com.myxpends.dto.BankConnectionDto;
import com.myxpends.dto.enablebanking.AspspDto;
import com.myxpends.dto.enablebanking.AuthRequest;
import com.myxpends.dto.enablebanking.AuthResponse;
import com.myxpends.dto.enablebanking.SessionResponse;
import com.myxpends.entity.BankAccount;
import com.myxpends.entity.BankConnection;
import com.myxpends.entity.ConnectionStatus;
import com.myxpends.exception.BankConnectionException;
import com.myxpends.integration.enablebanking.EnableBankingClient;
import com.myxpends.repository.BankConnectionRepository;
import com.myxpends.service.BankConnectionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@ConditionalOnProperty(prefix = "enablebanking", name = "app-id")
public class BankConnectionServiceImpl implements BankConnectionService {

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
    private final Clock clock;

    @Autowired
    public BankConnectionServiceImpl(EnableBankingClient client, EnableBankingProperties properties,
                                     BankConnectionRepository connectionRepository) {
        this(client, properties, connectionRepository, Clock.systemUTC());
    }

    BankConnectionServiceImpl(EnableBankingClient client, EnableBankingProperties properties,
                              BankConnectionRepository connectionRepository, Clock clock) {
        this.client = client;
        this.properties = properties;
        this.connectionRepository = connectionRepository;
        this.clock = clock;
    }

    @Override
    public List<AspspDto> availableBanks() {
        return client.getAspsps(properties.country()).stream()
                .filter(bank -> bank.supports(properties.psuType()))
                .sorted(Comparator.comparing(AspspDto::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    @Transactional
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

    @Override
    @Transactional(noRollbackFor = BankConnectionException.class)
    public int completeConnection(String code, String state, String error, String errorDescription) {
        BankConnection connection = state == null ? null : connectionRepository.findByState(state).orElse(null);
        if (connection == null || connection.getStatus() != ConnectionStatus.PENDING) {
            throw new BankConnectionException("This bank login is not valid any more. Please start again.");
        }
        if (error != null || code == null || code.isBlank()) {
            connection.fail();
            throw new BankConnectionException("The bank login was not completed: "
                    + (errorDescription != null ? errorDescription : error != null ? error : "no authorization code"));
        }

        SessionResponse session;
        try {
            session = client.createSession(code);
        } catch (BankConnectionException e) {
            connection.fail();
            throw e;
        }

        // A new login replaces the previous one for the same bank, whether it was still active or had expired.
        for (BankConnection old : connectionRepository.findByStatusInAndAspspNameAndAspspCountry(
                SHOWN_STATUSES, connection.getAspspName(), connection.getAspspCountry())) {
            old.replace();
        }
        connection.activate(session.sessionId(), parseValidUntil(session));
        List<SessionResponse.Account> accounts = session.accounts() == null ? List.of() : session.accounts();
        for (SessionResponse.Account account : accounts) {
            connection.addAccount(new BankAccount(
                    account.uid(),
                    account.identificationHash(),
                    maskIban(account.accountId() == null ? null : account.accountId().iban()),
                    account.name(),
                    account.currency()));
        }
        return accounts.size();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankConnectionDto> findActive() {
        Instant now = clock.instant();
        return connectionRepository.findByStatusInOrderByCreatedAtDesc(SHOWN_STATUSES).stream()
                .map(c -> BankConnectionDto.from(c, now))
                .toList();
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
