package com.mipisto.config;

import com.mipisto.service.LoginAttemptService;
import com.mipisto.service.UserAccountService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.session.ConcurrentSessionFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

/**
 * Every page needs a signed-in user, except sign-in and first-run setup. CSRF protection stays on:
 * the token is also sent in the XSRF-TOKEN cookie so the React app can echo it in the X-XSRF-TOKEN header.
 * Signed-out calls to /api get 401 (not a redirect to the sign-in page), so the frontend can react.
 */
@Configuration
public class SecurityConfig {

    private static final Duration REMEMBER_ME = Duration.ofDays(30);

    /**
     * Only files served by this app may run or load, so a script that gets into the page some other way does
     * not. Inline styles are allowed because the charts and dialogs position themselves with them.
     */
    private static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self'; "
            + "style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self' data:; connect-src 'self'; "
            + "object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   UserAccountService userAccountService,
                                                   UserDetailsService userDetailsService,
                                                   PersistentTokenRepository rememberMeTokens,
                                                   SessionRegistry sessionRegistry,
                                                   LoginAttemptService loginAttempts) throws Exception {
        // The page asked for before signing in, or the overview; and the wrong passwords are forgotten.
        SavedRequestAwareAuthenticationSuccessHandler signedIn = new SavedRequestAwareAuthenticationSuccessHandler() {
            @Override
            public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                                Authentication authentication) throws ServletException, IOException {
                loginAttempts.succeeded();
                super.onAuthenticationSuccess(request, response, authentication);
            }
        };
        signedIn.setDefaultTargetUrl("/");

        http
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/setup", "/error").permitAll()
                        // Fetched by the browser without cookies to add the app to the home screen; no data in them.
                        .requestMatchers("/favicon.svg", "/manifest.webmanifest", "/icons/**").permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .successHandler(signedIn)
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .deleteCookies("JSESSIONID", "remember-me"))
                .rememberMe(remember -> remember
                        .tokenRepository(rememberMeTokens)
                        .userDetailsService(userDetailsService)
                        .tokenValiditySeconds((int) REMEMBER_ME.toSeconds()))
                .csrf(csrf -> csrf.spa())
                .exceptionHandling(errors -> errors.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/api/**"))
                        // Everything else goes to the sign-in page, whatever the Accept header says.
                        .defaultAuthenticationEntryPointFor(
                                new LoginUrlAuthenticationEntryPoint("/login"), AnyRequestMatcher.INSTANCE))
                .sessionManagement(session -> {
                    session.sessionFixation(fixation -> fixation.changeSessionId());
                    // No limit on devices; the registry is what lets the others be signed out.
                    session.maximumSessions(-1).sessionRegistry(sessionRegistry)
                            .expiredSessionStrategy(event -> signedOutElsewhere(event.getRequest(), event.getResponse()));
                    session.addObjectPostProcessor(new ObjectPostProcessor<ConcurrentSessionFilter>() {
                        @Override
                        public <O extends ConcurrentSessionFilter> O postProcess(O filter) {
                            // By default, closing one session would also forget every remembered browser.
                            filter.setLogoutHandlers(List.of(new SecurityContextLogoutHandler()));
                            return filter;
                        }
                    });
                })
                .addFilterBefore(new LoginThrottleFilter(loginAttempts), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new SetupRedirectFilter(userAccountService), AuthorizationFilter.class);
        return http.build();
    }

    /** The answer to a device whose session was closed from another one: as if it had no session. */
    private static void signedOutElsewhere(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        } else {
            response.sendRedirect(request.getContextPath() + "/login");
        }
    }
}
