package com.mipisto.service.impl;

import com.mipisto.service.LoginAttemptService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class LoginAttemptServiceImpl implements LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptServiceImpl.class);

    static final int FREE_ATTEMPTS = 5;
    private static final Duration FIRST_WAIT = Duration.ofSeconds(5);
    static final Duration MAX_WAIT = Duration.ofMinutes(1);
    /** Old mistakes are forgotten after this long without a new one. */
    static final Duration MEMORY = Duration.ofMinutes(15);

    private final Clock clock;
    private int wrong;
    private Instant lastAttempt = Instant.EPOCH;
    private Instant blockedUntil = Instant.EPOCH;

    public LoginAttemptServiceImpl(Clock clock) {
        this.clock = clock;
    }

    @Override
    public synchronized boolean tryAttempt() {
        Instant now = clock.instant();
        if (now.isBefore(blockedUntil)) {
            return false;
        }
        if (lastAttempt.plus(MEMORY).isBefore(now)) {
            wrong = 0;
        }
        lastAttempt = now;
        wrong++;
        if (wrong >= FREE_ATTEMPTS) {
            Duration wait = FIRST_WAIT.multipliedBy(1L << Math.min(wrong - FREE_ATTEMPTS, 10));
            blockedUntil = now.plus(wait.compareTo(MAX_WAIT) > 0 ? MAX_WAIT : wait);
        }
        if (wrong > 1) {
            log.warn("{} wrong passwords in a row before this attempt", wrong - 1);
        }
        return true;
    }

    @Override
    public synchronized void succeeded() {
        wrong = 0;
        blockedUntil = Instant.EPOCH;
    }

    @Override
    public synchronized long secondsToWait() {
        Duration left = Duration.between(clock.instant(), blockedUntil);
        return left.isPositive() ? left.plusMillis(999).toSeconds() : 0;
    }
}
