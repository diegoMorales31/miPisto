package com.mipisto.config;

import com.mipisto.repository.RememberMeTokenRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.session.HttpSessionEventPublisher;

import javax.sql.DataSource;

/** Beans shared by the security setup and the account service (kept apart to avoid a dependency cycle). */
@Configuration
public class PasswordConfig {

    /** BCrypt by default; the stored hash carries its algorithm id, so it can be upgraded later. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** "Remember me" tokens in the persistent_logins table (created by Flyway V5). */
    @Bean
    public RememberMeTokenRepository rememberMeTokenRepository(DataSource dataSource) {
        return new RememberMeTokenRepository(dataSource);
    }

    /** The open sessions, to be able to sign out the other devices. */
    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    /** Tells the registry when a session ends, so it does not grow for ever. */
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }
}
