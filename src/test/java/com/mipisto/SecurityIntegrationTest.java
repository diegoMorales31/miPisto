package com.mipisto;

import com.mipisto.service.SetupCode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The whole sign-in flow against the real security setup, in order: setup → sign in → pages → sign out. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:securitytest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SecurityIntegrationTest {

    private static final String PASSWORD = "a long test password";
    private static final String[] APP_ICON_FILES = {
            "/favicon.svg", "/manifest.webmanifest", "/icons/apple-touch-icon.png", "/icons/icon-192.png",
            "/icons/icon-512.png", "/icons/icon-maskable-512.png"};

    @Autowired
    private MockMvc mvc;
    @Autowired
    private SetupCode setupCode;

    @Test
    @Order(1)
    void beforeSetupEveryPageLeadsToSetup() throws Exception {
        mvc.perform(get("/transactions")).andExpect(redirectedUrl("/setup"));
        mvc.perform(get("/login")).andExpect(redirectedUrl("/setup"));
        mvc.perform(get("/api/transactions")).andExpect(status().isUnauthorized());
        for (String file : APP_ICON_FILES) {
            mvc.perform(get(file)).andExpect(status().is(org.hamcrest.Matchers.not(302)));
        }
        mvc.perform(get("/setup")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Create your account")));
    }

    @Test
    @Order(2)
    void setupRejectsWithoutCsrfAndWithBadInput() throws Exception {
        mvc.perform(post("/setup").param("username", "owner").param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(status().isForbidden());
        mvc.perform(post("/setup").with(csrf()).param("code", setupCode.value()).param("username", "owner").param("password", "short")
                        .param("confirmPassword", "short"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("at least 12")));
    }

    @Test
    @Order(3)
    void setupCreatesAccountOnceThenCloses() throws Exception {
        mvc.perform(post("/setup").with(csrf()).param("code", setupCode.value()).param("username", "owner").param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(redirectedUrl("/login"));
        mvc.perform(get("/setup")).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/setup").with(csrf()).param("code", setupCode.value()).param("username", "intruder").param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @Order(4)
    void pagesNeedSignIn() throws Exception {
        mvc.perform(get("/transactions")).andExpect(status().is3xxRedirection()).andExpect(unauthenticated());
        mvc.perform(get("/api/categories")).andExpect(status().isUnauthorized());
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Welcome")));
        // The browser fetches these without cookies to add the app to the home screen.
        for (String file : APP_ICON_FILES) {
            mvc.perform(get(file)).andExpect(unauthenticated()).andExpect(status().is(org.hamcrest.Matchers.not(302)));
        }
        mvc.perform(get("/icons/../api/categories")).andExpect(status().is(org.hamcrest.Matchers.not(200)));
    }

    @Test
    @Order(5)
    void signInWorksOnlyWithTheRightPassword() throws Exception {
        mvc.perform(formLogin("/login").user("owner").password("wrong password here"))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        mvc.perform(formLogin("/login").user("intruder").password(PASSWORD))
                .andExpect(unauthenticated());
        mvc.perform(formLogin("/login").user("owner").password(PASSWORD))
                .andExpect(redirectedUrl("/")).andExpect(authenticated().withUsername("owner"));
    }

    @Test
    @Order(6)
    void signedInPagesRenderAndSignOutWorks() throws Exception {
        var session = mvc.perform(formLogin("/login").user("owner").password(PASSWORD))
                .andReturn().getRequest().getSession();
        // Every React page is served by the same index.html (built from frontend/).
        for (String page : new String[] {"/", "/transactions", "/budget", "/plans", "/bank", "/account"}) {
            mvc.perform(get(page).session((org.springframework.mock.web.MockHttpSession) session))
                    .andExpect(status().isOk())
                    .andExpect(forwardedUrl("/index.html"));
        }
        mvc.perform(get("/api/me").session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("owner")));
        mvc.perform(post("/logout").with(csrf()).session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(redirectedUrl("/login?logout"));
    }
}
