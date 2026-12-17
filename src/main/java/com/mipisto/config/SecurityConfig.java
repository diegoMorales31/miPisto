package com.mipisto.config;

import com.mipisto.service.UserAccountService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.time.Duration;

/**
 * Every page needs a signed-in user, except sign-in and first-run setup. CSRF protection stays on:
 * the token is also sent in the XSRF-TOKEN cookie so the React app can echo it in the X-XSRF-TOKEN header.
 * Signed-out calls to /api get 401 (not a redirect to the sign-in page), so the frontend can react.
 */
@Configuration
public class SecurityConfig {

    private static final Duration REMEMBER_ME = Duration.ofDays(30);

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   UserAccountService userAccountService,
                                                   UserDetailsService userDetailsService,
                                                   PersistentTokenRepository rememberMeTokens) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/setup", "/error").permitAll()
                        // Fetched by the browser without cookies to add the app to the home screen; no data in them.
                        .requestMatchers("/favicon.svg", "/manifest.webmanifest", "/icons/**").permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/", false)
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
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                .addFilterBefore(new SetupRedirectFilter(userAccountService), AuthorizationFilter.class);
        return http.build();
    }
}
