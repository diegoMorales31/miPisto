package com.mipisto.integration.enablebanking;

import com.mipisto.config.EnableBankingProperties;
import com.mipisto.dto.enablebanking.ApiTransaction;
import com.mipisto.dto.enablebanking.AspspDto;
import com.mipisto.dto.enablebanking.AspspListResponse;
import com.mipisto.dto.enablebanking.AuthRequest;
import com.mipisto.dto.enablebanking.AuthResponse;
import com.mipisto.dto.enablebanking.BalancesResponse;
import com.mipisto.dto.enablebanking.ApiBalance;
import com.mipisto.dto.enablebanking.SessionResponse;
import com.mipisto.dto.enablebanking.TransactionsResponse;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.integration.PsuContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Thin wrapper around the Enable Banking REST API (https://enablebanking.com/docs/api/reference/). */
@Component
@ConditionalOnProperty(prefix = "enablebanking", name = "app-id")
public class EnableBankingClient {

    private static final Logger log = LoggerFactory.getLogger(EnableBankingClient.class);

    /** Safety stop for pagination. */
    private static final int MAX_PAGES = 100;
    /** How long each country's list of required PSU headers is reused (it is metadata, not bank data). */
    private static final Duration BANK_LIST_TTL = Duration.ofHours(24);
    /** Sent when a bank names no required PSU headers: one is enough to mark the user as present. */
    private static final List<String> DEFAULT_PSU_HEADERS = List.of("Psu-Ip-Address", "Psu-User-Agent");

    private record CachedBanks(Map<String, List<String>> requiredHeadersByBank, Instant fetchedAt) {
    }

    private final RestClient restClient;
    private final Clock clock;
    private final Map<String, CachedBanks> banksByCountry = new ConcurrentHashMap<>();

    public EnableBankingClient(RestClient.Builder builder, EnableBankingProperties properties,
                               EnableBankingJwtSigner signer, Clock clock) {
        this.clock = clock;
        this.restClient = builder
                .baseUrl(properties.apiUrl().toString())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().setBearerAuth(signer.token());
                    return execution.execute(request, body);
                })
                .build();
    }

    public List<AspspDto> getAspsps(String country) {
        AspspListResponse response = call("list banks", () -> restClient.get()
                .uri("/aspsps?country={country}", country)
                .retrieve()
                .body(AspspListResponse.class));
        return response == null || response.aspsps() == null ? List.of() : response.aspsps();
    }

    public AuthResponse startAuthorization(AuthRequest request) {
        return call("start bank login", () -> restClient.post()
                .uri("/auth")
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AuthResponse.class));
    }

    public SessionResponse createSession(String code) {
        return call("create session", () -> restClient.post()
                .uri("/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", code))
                .retrieve()
                .body(SessionResponse.class));
    }

    /**
     * Ends a session. Enable Banking also closes the consent at the bank "if possible"
     * (DELETE /sessions/{session_id}, answers 200 {"message": "OK"}).
     */
    public void deleteSession(String sessionId) {
        call("close the session", () -> restClient.delete()
                .uri("/sessions/{id}", sessionId)
                .retrieve()
                .toBodilessEntity());
    }

    /** All transactions of an account between the dates (inclusive), read in the background (no user present). */
    public List<ApiTransaction> getTransactions(String accountUid, LocalDate from, LocalDate to) {
        return fetchTransactions(accountUid, from, to, Map.of());
    }

    /**
     * All transactions of an account between the dates (inclusive), following continuation keys. With a
     * {@code psu} the read counts as "user present" when the bank accepts it (see {@link #psuHeaders}).
     */
    public List<ApiTransaction> getTransactions(String accountUid, LocalDate from, LocalDate to,
                                                String bankName, String country, PsuContext psu) {
        return withPsuFallback("transactions", psuHeaders(bankName, country, psu),
                headers -> fetchTransactions(accountUid, from, to, headers));
    }

    private List<ApiTransaction> fetchTransactions(String accountUid, LocalDate from, LocalDate to,
                                                   Map<String, String> psuHeaders) {
        List<ApiTransaction> all = new ArrayList<>();
        String continuationKey = null;
        for (int page = 0; page < MAX_PAGES; page++) {
            String key = continuationKey;
            TransactionsResponse response = call("fetch transactions", () -> restClient.get()
                    .uri(uri -> {
                        uri.path("/accounts/{uid}/transactions")
                                .queryParam("date_from", from)
                                .queryParam("date_to", to);
                        if (key != null) {
                            uri.queryParam("continuation_key", key);
                        }
                        return uri.build(accountUid);
                    })
                    .headers(h -> psuHeaders.forEach(h::set))
                    .retrieve()
                    .body(TransactionsResponse.class));
            if (response == null) {
                break;
            }
            if (response.transactions() != null) {
                all.addAll(response.transactions());
            }
            continuationKey = response.continuationKey();
            if (continuationKey == null || continuationKey.isBlank()) {
                break;
            }
        }
        return all;
    }

    /** Current balances of an account (usually several types, e.g. available and booked), read in the background. */
    public List<ApiBalance> getBalances(String accountUid) {
        return fetchBalances(accountUid, Map.of());
    }

    /** Current balances of an account; with a {@code psu} the read counts as "user present" when possible. */
    public List<ApiBalance> getBalances(String accountUid, String bankName, String country, PsuContext psu) {
        return withPsuFallback("balances", psuHeaders(bankName, country, psu),
                headers -> fetchBalances(accountUid, headers));
    }

    private List<ApiBalance> fetchBalances(String accountUid, Map<String, String> psuHeaders) {
        BalancesResponse response = call("fetch balances", () -> restClient.get()
                .uri("/accounts/{uid}/balances", accountUid)
                .headers(h -> psuHeaders.forEach(h::set))
                .retrieve()
                .body(BalancesResponse.class));
        return response == null || response.balances() == null ? List.of() : response.balances();
    }

    /**
     * The PSU headers to send for a read from {@code bankName}. Enable Banking's rule: all of the headers the
     * bank requires (user present), or none (background); a partial set is refused with 422. So:
     * no {@code psu} → none; the bank requires some and we have them all → exactly those; it requires one we
     * cannot fill → none; it names none (or the list cannot be read) → IP address and user agent.
     */
    Map<String, String> psuHeaders(String bankName, String country, PsuContext psu) {
        if (psu == null) {
            return Map.of();
        }
        Map<String, String> available = new LinkedHashMap<>();
        psu.availableHeaders().forEach((name, value) -> available.put(name.toLowerCase(Locale.ROOT), value));
        List<String> required = requiredPsuHeaders(bankName, country);
        boolean bankNamesHeaders = required != null && !required.isEmpty();
        Map<String, String> headers = new LinkedHashMap<>();
        for (String name : bankNamesHeaders ? required : DEFAULT_PSU_HEADERS) {
            String value = available.get(name.toLowerCase(Locale.ROOT));
            if (value == null) {
                if (!bankNamesHeaders) {
                    continue;
                }
                log.info("{} requires the PSU header {}, which MiPisto cannot provide: reading in the background",
                        bankName, name);
                return Map.of();
            }
            headers.put(name, value);
        }
        return headers;
    }

    /** The bank's required PSU headers, from GET /aspsps (cached per country); null when unknown. */
    private List<String> requiredPsuHeaders(String bankName, String country) {
        if (bankName == null || country == null) {
            return null;
        }
        CachedBanks cached = banksByCountry.get(country);
        if (cached == null || cached.fetchedAt().plus(BANK_LIST_TTL).isBefore(clock.instant())) {
            try {
                Map<String, List<String>> byBank = new LinkedHashMap<>();
                for (AspspDto bank : getAspsps(country)) {
                    byBank.put(bank.name(), bank.requiredPsuHeaders() == null ? List.of() : bank.requiredPsuHeaders());
                }
                cached = new CachedBanks(byBank, clock.instant());
                banksByCountry.put(country, cached);
            } catch (BankConnectionException e) {
                log.warn("Could not read the banks' required PSU headers: {}", e.getMessage());
                return null;
            }
        }
        return cached.requiredHeadersByBank().get(bankName);
    }

    /**
     * Tries the read as "user present"; if the bank refuses that request (a 4xx that is neither an ended
     * session nor the daily limit, e.g. it does not accept the local IP address), reads once more in the
     * background, so a user-present sync is never worse than a background one.
     */
    private <T> T withPsuFallback(String what, Map<String, String> psuHeaders, Function<Map<String, String>, T> read) {
        if (psuHeaders.isEmpty()) {
            return read.apply(Map.of());
        }
        try {
            return read.apply(psuHeaders);
        } catch (BankConnectionException e) {
            if (!e.isClientError() || e.isSessionGone() || e.isRateLimited()) {
                throw e;
            }
            log.warn("The bank refused the user-present read of {} ({}); reading again in the background",
                    what, e.getErrorCode() != null ? e.getErrorCode() : "no error code");
            return read.apply(Map.of());
        }
    }

    private static final Pattern ERROR_CODE = Pattern.compile("\"error\"\\s*:\\s*\"([A-Z_]+)\"");

    /** The "error" code of an Enable Banking error body, e.g. "EXPIRED_SESSION"; null when absent. */
    static String errorCode(String body) {
        if (body == null) {
            return null;
        }
        Matcher m = ERROR_CODE.matcher(body);
        return m.find() ? m.group(1) : null;
    }

    /**
     * What Enable Banking answered never reaches the message, the log or the cause: the body can hold bank
     * data, and it means nothing to the user. The HTTP status and the error code are enough to look it up.
     */
    private static <T> T call(String action, Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException e) {
            String code = errorCode(e.getResponseBodyAsString());
            int status = e.getStatusCode().value();
            throw new BankConnectionException("Enable Banking could not " + action + " (HTTP " + status
                    + (code != null ? ", " + code : "") + "). Try again later.", code, status, null);
        } catch (RestClientException e) {
            log.warn("Enable Banking could not {}: {}", action, e.getMostSpecificCause().getClass().getSimpleName());
            throw new BankConnectionException("Enable Banking could not " + action
                    + ": it did not answer, or the answer could not be read. Try again later.");
        }
    }
}
