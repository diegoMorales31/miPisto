package com.myxpends.integration.enablebanking;

import com.myxpends.config.EnableBankingProperties;
import com.myxpends.dto.enablebanking.ApiTransaction;
import com.myxpends.exception.BankConnectionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EnableBankingClientTest {

    private static final String API = "https://api.example.test";

    private MockRestServiceServer server;
    private EnableBankingClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        EnableBankingJwtSigner signer = mock(EnableBankingJwtSigner.class);
        when(signer.token()).thenReturn("test-jwt");
        var properties = new EnableBankingProperties("app", null, URI.create(API), "https://localhost:8443/bank/callback", "ES", "personal");
        client = new EnableBankingClient(builder, properties, signer);
    }

    @Test
    void followsContinuationKeysAndSendsBearerToken() {
        server.expect(requestTo(API + "/accounts/acc-1/transactions?date_from=2026-11-01&date_to=2026-11-26"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer test-jwt"))
                .andRespond(withSuccess("""
                        {"transactions":[{"entry_reference":"r1","transaction_amount":{"amount":"12.30","currency":"EUR"},
                          "credit_debit_indicator":"DBIT","status":"BOOK","booking_date":"2026-11-03",
                          "creditor":{"name":"MERCADONA"},"remittance_information":["COMPRA MERCADONA"],
                          "some_new_field":{"x":1}}],
                         "continuation_key":"page2"}""", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/accounts/acc-1/transactions?date_from=2026-11-01&date_to=2026-11-26&continuation_key=page2"))
                .andRespond(withSuccess("""
                        {"transactions":[{"entry_reference":"r2","transaction_amount":{"amount":"5.00","currency":"EUR"},
                          "credit_debit_indicator":"CRDT","status":"BOOK","booking_date":"2026-11-04"}],
                         "continuation_key":null}""", MediaType.APPLICATION_JSON));

        List<ApiTransaction> result = client.getTransactions("acc-1", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 26));

        assertThat(result).extracting(ApiTransaction::entryReference).containsExactly("r1", "r2");
        assertThat(result.getFirst().creditor().name()).isEqualTo("MERCADONA");
        assertThat(result.getFirst().transactionAmount().amount()).isEqualTo("12.30");
        server.verify();
    }

    @Test
    void createSessionPostsCodeAndParsesAccounts() {
        server.expect(requestTo(API + "/sessions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"code\":\"abc\"}"))
                .andRespond(withSuccess("""
                        {"session_id":"s-1","access":{"valid_until":"2027-05-24T10:00:00.000000+00:00"},
                         "accounts":[{"uid":"u-1","account_id":{"iban":"ES9121000418450200051332"},"name":"Cuenta",
                                      "currency":"EUR","identification_hash":"h-1"}]}""", MediaType.APPLICATION_JSON));

        var session = client.createSession("abc");

        assertThat(session.sessionId()).isEqualTo("s-1");
        assertThat(session.accounts()).singleElement().satisfies(a -> {
            assertThat(a.uid()).isEqualTo("u-1");
            assertThat(a.accountId().iban()).isEqualTo("ES9121000418450200051332");
            assertThat(a.identificationHash()).isEqualTo("h-1");
        });
    }

    @Test
    void apiErrorsBecomeBankConnectionExceptionWithBody() {
        server.expect(requestTo(API + "/aspsps?country=ES"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"Invalid JWT\",\"code\":401}"));

        assertThatThrownBy(() -> client.getAspsps("ES"))
                .isInstanceOf(BankConnectionException.class)
                .hasMessageContaining("HTTP 401")
                .hasMessageContaining("Invalid JWT");
    }

    @Test
    void expiredSessionKeepsTheErrorCodeSoTheAppCanAskToReconnect() {
        server.expect(requestTo(API + "/accounts/acc-1/balances"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":401,\"message\":\"Session expired\",\"error\":\"EXPIRED_SESSION\",\"detail\":null}"));

        assertThatThrownBy(() -> client.getBalances("acc-1"))
                .isInstanceOfSatisfying(BankConnectionException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo("EXPIRED_SESSION");
                    assertThat(e.isSessionGone()).isTrue();
                    assertThat(e.userReason()).startsWith("bank access has expired");
                });
    }

    @Test
    void errorCodeIsReadFromTheBody() {
        assertThat(EnableBankingClient.errorCode("{\"error\": \"ASPSP_RATE_LIMIT_EXCEEDED\"}")).isEqualTo("ASPSP_RATE_LIMIT_EXCEEDED");
        assertThat(EnableBankingClient.errorCode("{\"message\":\"Invalid JWT\"}")).isNull();
        assertThat(EnableBankingClient.errorCode(null)).isNull();
    }
}
