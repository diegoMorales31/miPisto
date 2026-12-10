package com.myxpends.config;

import com.myxpends.service.UserAccountService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;

import java.time.Duration;

/** Every page needs a signed-in user, except sign-in and first-run setup. CSRF protection stays on. */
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
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/transactions", false)
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .deleteCookies("JSESSIONID", "remember-me"))
                .rememberMe(remember -> remember
                        .tokenRepository(rememberMeTokens)
                        .userDetailsService(userDetailsService)
                        .tokenValiditySeconds((int) REMEMBER_ME.toSeconds()))
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                .addFilterBefore(new SetupRedirectFilter(userAccountService), AuthorizationFilter.class);
        return http.build();
    }
}
