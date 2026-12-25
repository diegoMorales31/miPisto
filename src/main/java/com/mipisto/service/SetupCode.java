package com.mipisto.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;

/**
 * Printed in the server's log while there is no account, and asked for to create it, so only whoever runs
 * the app can. New on every start.
 */
@Component
public class SetupCode {

    private static final Logger log = LoggerFactory.getLogger(SetupCode.class);
    /** Without the letters and digits that look alike. */
    private static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private final String code;

    public SetupCode() {
        StringBuilder text = new StringBuilder();
        new SecureRandom().ints(8, 0, ALPHABET.length()).forEach(i -> text.append(ALPHABET.charAt(i)));
        this.code = text.insert(4, '-').toString();
    }

    void print() {
        log.warn("There is no account yet. To create it, open the app and enter this setup code: {}", code);
    }

    /** Spaces, dashes and case don't matter. */
    public boolean matches(String entered) {
        return entered != null && MessageDigest.isEqual(plain(code), plain(entered));
    }

    public String value() {
        return code;
    }

    private static byte[] plain(String text) {
        return text.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
    }

    /** Prints the code at startup, only when it is needed. */
    @Component
    static class Announcer {

        private final SetupCode setupCode;
        private final UserAccountService accounts;

        Announcer(SetupCode setupCode, UserAccountService accounts) {
            this.setupCode = setupCode;
            this.accounts = accounts;
        }

        @EventListener(ApplicationReadyEvent.class)
        void printIfNeeded() {
            if (!accounts.hasAnyUser()) {
                setupCode.print();
            }
        }
    }
}
