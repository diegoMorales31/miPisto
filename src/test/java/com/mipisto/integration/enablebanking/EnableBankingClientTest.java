package com.mipisto.integration.enablebanking;

import com.mipisto.config.EnableBankingProperties;
import com.mipisto.dto.enablebanking.ApiTransaction;
import com.mipisto.exception.BankConnectionException;
import com.mipisto.integration.PsuContext;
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
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.ExpectedCount.once;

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
        client = new EnableBankingClient(builder, properties, signer, java.time.Clock.systemUTC());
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
    void apiErrorsNeverCarryTheAnswerOfTheBank() {
        server.expect(requestTo(API + "/aspsps?country=ES"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"Secret detail\",\"code\":401,\"error\":\"UNAUTHORIZED_ACCESS\"}"));

        assertThatThrownBy(() -> client.getAspsps("ES"))
                .isInstanceOf(BankConnectionException.class)
                .hasMessage("Enable Banking could not list banks (HTTP 401, UNAUTHORIZED_ACCESS). Try again later.")
                .hasNoCause();
    }

    @Test
    void anUnreadableAnswerIsNotQuoted() {
        server.expect(requestTo(API + "/aspsps?country=ES"))
                .andRespond(withStatus(HttpStatus.OK).contentType(MediaType.APPLICATION_JSON).body("Secret detail"));

        assertThatThrownBy(() -> client.getAspsps("ES"))
                .isInstanceOf(BankConnectionException.class)
                .hasMessage("Enable Banking could not list banks: it did not answer, or the answer could not be read. Try again later.")
                .hasNoCause();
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

    // --- PSU headers: "user present" reads (Enable Banking: all required headers, or none) ---

    private static final PsuContext BROWSER = new PsuContext("127.0.0.1", "Mozilla/5.0 Test", null,
            "application/json", null, "gzip", "es-ES");
    private static final String BALANCES = API + "/accounts/acc-1/balances";
    private static final String NO_BALANCES = "{\"balances\":[]}";

    private void banksRequire(String requiredHeadersJson) {
        server.expect(once(), requestTo(API + "/aspsps?country=ES"))
                .andRespond(withSuccess("{\"aspsps\":[{\"name\":\"Banco Santander\",\"country\":\"ES\","
                        + "\"required_psu_headers\":" + requiredHeadersJson + "}]}", MediaType.APPLICATION_JSON));
    }

    @Test
    void sendsExactlyTheHeadersTheBankRequires() {
        banksRequire("[\"Psu-Ip-Address\",\"Psu-Accept-Language\"]");
        server.expect(requestTo(BALANCES))
                .andExpect(header("Psu-Ip-Address", "127.0.0.1"))
                .andExpect(header("Psu-Accept-Language", "es-ES"))
                .andExpect(headerDoesNotExist("Psu-User-Agent"))
                .andRespond(withSuccess(NO_BALANCES, MediaType.APPLICATION_JSON));

        client.getBalances("acc-1", "Banco Santander", "ES", BROWSER);
        server.verify();
    }

    @Test
    void whenTheBankNamesNoHeadersSendsIpAddressAndUserAgent() {
        banksRequire("[]");
        server.expect(requestTo(BALANCES))
                .andExpect(header("Psu-Ip-Address", "127.0.0.1"))
                .andExpect(header("Psu-User-Agent", "Mozilla/5.0 Test"))
                .andExpect(headerDoesNotExist("Psu-Accept"))
                .andRespond(withSuccess(NO_BALANCES, MediaType.APPLICATION_JSON));

        client.getBalances("acc-1", "Banco Santander", "ES", BROWSER);
        server.verify();
    }

    @Test
    void aRequiredHeaderWeCannotFillMeansABackgroundReadWithNoHeaders() {
        banksRequire("[\"Psu-Ip-Address\",\"Psu-Geo-Location\"]");
        server.expect(requestTo(BALANCES))
                .andExpect(headerDoesNotExist("Psu-Ip-Address"))
                .andExpect(headerDoesNotExist("Psu-Geo-Location"))
                .andRespond(withSuccess(NO_BALANCES, MediaType.APPLICATION_JSON));

        client.getBalances("acc-1", "Banco Santander", "ES", BROWSER);
        server.verify();
    }

    @Test
    void backgroundReadsSendNoHeadersAndDoNotAskForTheBankList() {
        server.expect(requestTo(BALANCES))
                .andExpect(headerDoesNotExist("Psu-Ip-Address"))
                .andExpect(headerDoesNotExist("Psu-User-Agent"))
                .andRespond(withSuccess(NO_BALANCES, MediaType.APPLICATION_JSON));

        client.getBalances("acc-1", "Banco Santander", "ES", null);
        server.verify();
    }

    @Test
    void aRefusedUserPresentReadIsRetriedOnceInTheBackground() {
        banksRequire("[]");
        server.expect(requestTo(BALANCES))
                .andExpect(header("Psu-Ip-Address", "127.0.0.1"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":400,\"error\":\"WRONG_REQUEST_PARAMETERS\"}"));
        server.expect(requestTo(BALANCES))
                .andExpect(headerDoesNotExist("Psu-Ip-Address"))
                .andRespond(withSuccess(NO_BALANCES, MediaType.APPLICATION_JSON));

        assertThat(client.getBalances("acc-1", "Banco Santander", "ES", BROWSER)).isEmpty();
        server.verify();
    }

    @Test
    void theDailyLimitIsNotRetried() {
        banksRequire("[]");
        server.expect(once(), requestTo(BALANCES))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":429,\"error\":\"ASPSP_RATE_LIMIT_EXCEEDED\"}"));

        assertThatThrownBy(() -> client.getBalances("acc-1", "Banco Santander", "ES", BROWSER))
                .isInstanceOfSatisfying(BankConnectionException.class, e -> assertThat(e.isRateLimited()).isTrue());
        server.verify();
    }

    @Test
    void theBankListIsAskedOncePerCountryAndReused() {
        banksRequire("[]");
        server.expect(requestTo(BALANCES)).andRespond(withSuccess(NO_BALANCES, MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/accounts/acc-1/transactions?date_from=2026-12-01&date_to=2026-12-14"))
                .andExpect(header("Psu-Ip-Address", "127.0.0.1"))
                .andRespond(withSuccess("{\"transactions\":[]}", MediaType.APPLICATION_JSON));

        client.getBalances("acc-1", "Banco Santander", "ES", BROWSER);
        client.getTransactions("acc-1", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 14), "Banco Santander", "ES", BROWSER);
        server.verify();
    }
}
