package com.myxpends.integration.enablebanking;

import com.myxpends.config.EnableBankingProperties;
import com.myxpends.dto.enablebanking.ApiTransaction;
import com.myxpends.dto.enablebanking.AspspDto;
import com.myxpends.dto.enablebanking.AspspListResponse;
import com.myxpends.dto.enablebanking.AuthRequest;
import com.myxpends.dto.enablebanking.AuthResponse;
import com.myxpends.dto.enablebanking.BalancesResponse;
import com.myxpends.dto.enablebanking.ApiBalance;
import com.myxpends.dto.enablebanking.SessionResponse;
import com.myxpends.dto.enablebanking.TransactionsResponse;
import com.myxpends.exception.BankConnectionException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Thin wrapper around the Enable Banking REST API (https://enablebanking.com/docs/api/reference/). */
@Component
@ConditionalOnProperty(prefix = "enablebanking", name = "app-id")
public class EnableBankingClient {

    /** Safety stop for pagination. */
    private static final int MAX_PAGES = 100;

    private final RestClient restClient;

    public EnableBankingClient(RestClient.Builder builder, EnableBankingProperties properties,
                               EnableBankingJwtSigner signer) {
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

    /** All transactions of an account between the dates (inclusive), following continuation keys. */
    public List<ApiTransaction> getTransactions(String accountUid, LocalDate from, LocalDate to) {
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

    /** Current balances of an account (usually several types, e.g. available and booked). */
    public List<ApiBalance> getBalances(String accountUid) {
        BalancesResponse response = call("fetch balances", () -> restClient.get()
                .uri("/accounts/{uid}/balances", accountUid)
                .retrieve()
                .body(BalancesResponse.class));
        return response == null || response.balances() == null ? List.of() : response.balances();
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

    private static <T> T call(String action, Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException e) {
            String body = e.getResponseBodyAsString();
            throw new BankConnectionException("Enable Banking could not " + action + " (HTTP "
                    + e.getStatusCode().value() + "): " + body, errorCode(body), e);
        } catch (RestClientException e) {
            throw new BankConnectionException("Enable Banking could not " + action + ": " + e.getMessage(), e);
        }
    }
}
