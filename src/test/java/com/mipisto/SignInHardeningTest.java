package com.mipisto;

import com.mipisto.entity.AppUser;
import com.mipisto.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Several browsers against the real server: who stays signed in, and how fast passwords can be guessed. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:hardening;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD, classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SignInHardeningTest {

    private static final String OLD = "the owner password";
    private static final String NEW = "a brand new password";

    @LocalServerPort
    private int port;
    @Autowired
    private AppUserRepository users;
    @Autowired
    private PasswordEncoder encoder;
    @Autowired
    private JdbcTemplate jdbc;

    /** One browser, with its own cookies. */
    private class Browser {
        private final CookieManager cookies = new CookieManager();
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();

        HttpResponse<String> send(String method, String path, String type, String body) throws Exception {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .method(method, HttpRequest.BodyPublishers.ofString(body)).header("Content-Type", type);
            cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("XSRF-TOKEN"))
                    .findFirst().ifPresent(c -> request.header("X-XSRF-TOKEN", c.getValue()));
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }

        /** Where the sign-in leads: "/" when it worked. */
        String signIn(String password, boolean remember) throws Exception {
            send("GET", "/login", "text/plain", "");
            return send("POST", "/login", "application/x-www-form-urlencoded", "username=owner&password="
                    + URLEncoder.encode(password, StandardCharsets.UTF_8) + (remember ? "&remember-me=on" : ""))
                    .headers().firstValue("Location").orElse("").replaceFirst("^http://[^/]+", "");
        }

        int me() throws Exception {
            return send("GET", "/api/me", "text/plain", "").statusCode();
        }

        HttpResponse<String> changePassword(String current, String next) throws Exception {
            return send("POST", "/api/account/password", "application/json", """
                    {"currentPassword":"%s","newPassword":"%s","confirmPassword":"%s"}""".formatted(current, next, next));
        }

        /** As after a restart or half an hour idle: only the "keep me signed in" cookie is left. */
        void loseSession() {
            for (HttpCookie c : List.copyOf(cookies.getCookieStore().getCookies())) {
                if (c.getName().equals("JSESSIONID")) {
                    cookies.getCookieStore().getURIs().forEach(uri -> cookies.getCookieStore().remove(uri, c));
                }
            }
        }
    }

    @BeforeEach
    void owner() {
        jdbc.execute("DELETE FROM persistent_logins");
        users.deleteAll();
        users.save(new AppUser("owner", encoder.encode(OLD), Instant.now()));
    }

    private Browser signedIn(boolean remember) throws Exception {
        Browser browser = new Browser();
        assertThat(browser.signIn(OLD, remember)).isEqualTo("/");
        assertThat(browser.me()).isEqualTo(200);
        return browser;
    }

    @Test
    void changingThePasswordSignsOutEveryOtherBrowser() throws Exception {
        Browser mine = signedIn(true);
        Browser plain = signedIn(false);
        Browser remembered = signedIn(true);
        Browser backFromTheCookie = signedIn(true);
        backFromTheCookie.loseSession();
        assertThat(backFromTheCookie.me()).as("signed in again by the cookie").isEqualTo(200);

        assertThat(mine.changePassword(OLD, NEW).statusCode()).isEqualTo(204);

        assertThat(plain.me()).isEqualTo(401);
        assertThat(remembered.me()).isEqualTo(401);
        assertThat(backFromTheCookie.me()).isEqualTo(401);
        assertThat(backFromTheCookie.me()).as("and the cookie does not let it back in").isEqualTo(401);
        assertThat(mine.me()).isEqualTo(200);
        mine.loseSession();
        assertThat(mine.me()).as("this browser is still remembered").isEqualTo(200);
        assertThat(plain.signIn(NEW, false)).isEqualTo("/");
    }

    @Test
    void signOutOtherDevicesKeepsOnlyThisOne() throws Exception {
        Browser mine = signedIn(false);
        Browser phone = signedIn(true);

        assertThat(mine.send("POST", "/api/account/sign-out-others", "application/json", "{}").statusCode()).isEqualTo(204);

        assertThat(phone.me()).isEqualTo(401);
        assertThat(mine.me()).isEqualTo(200);
        assertThat(phone.signIn(OLD, false)).isEqualTo("/");
    }

    @Test
    void afterFiveWrongPasswordsEvenTheRightOneHasToWait() throws Exception {
        Browser open = signedIn(false);
        Browser guesser = new Browser();
        for (int i = 0; i < 5; i++) {
            assertThat(guesser.signIn("wrong password " + i, false)).startsWith("/login?error");
        }

        assertThat(guesser.signIn(OLD, false)).startsWith("/login");
        assertThat(guesser.send("GET", "/login", "text/plain", "").body()).contains("Too many wrong passwords");
        assertThat(open.me()).as("who is already in is not affected").isEqualTo(200);
        assertThat(open.changePassword(OLD, NEW).body()).contains("Too many wrong passwords");

        Thread.sleep(5_500);
        assertThat(guesser.signIn(OLD, false)).isEqualTo("/");
    }

    @Test
    void guessingAtTheSameTimeDoesNotGetMoreTries() throws Exception {
        List<Callable<String>> guesses = Stream.generate(() -> (Callable<String>) () -> new Browser().signIn("wrong password", false))
                .limit(30).toList();
        List<String> answers;
        try (ExecutorService pool = Executors.newFixedThreadPool(15)) {
            answers = pool.invokeAll(guesses).stream().map(Future::resultNow).toList();
        }
        assertThat(answers.stream().filter(a -> a.startsWith("/login?error"))).hasSizeLessThanOrEqualTo(5);
    }

    @Test
    void wrongCurrentPasswordsAreLimitedToo() throws Exception {
        Browser mine = signedIn(false);
        for (int i = 0; i < 5; i++) {
            assertThat(mine.changePassword("wrong password " + i, NEW).body()).contains("not correct");
        }
        assertThat(mine.changePassword(OLD, NEW).body()).contains("Too many wrong passwords");
    }

    @Test
    void onlyTheAppsOwnScriptsMayRun() throws Exception {
        for (String page : List.of("/login", "/api/me")) {
            assertThat(new Browser().send("GET", page, "text/plain", "").headers().firstValue("Content-Security-Policy"))
                    .hasValueSatisfying(csp -> assertThat(csp).contains("script-src 'self'", "frame-ancestors 'none'")
                            .doesNotContain("unsafe-eval", "script-src 'self' 'unsafe-inline'"));
        }
    }
}
