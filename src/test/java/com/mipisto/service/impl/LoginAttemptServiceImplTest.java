package com.mipisto.service.impl;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptServiceImplTest {

    private Instant now = Instant.parse("2026-12-22T10:00:00Z");
    private final LoginAttemptServiceImpl attempts = new LoginAttemptServiceImpl(new Clock() {
        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    });

    private void fiveWrong() {
        for (int i = 0; i < 5; i++) {
            assertThat(attempts.secondsToWait()).isZero();
            assertThat(attempts.tryAttempt()).isTrue();
        }
    }

    @Test
    void theWaitDoublesUpToAMinute() {
        fiveWrong();
        for (long wait : new long[] {5, 10, 20, 40, 60, 60, 60}) {
            assertThat(attempts.secondsToWait()).isEqualTo(wait);
            assertThat(attempts.tryAttempt()).isFalse();
            now = now.plusSeconds(wait);
            assertThat(attempts.tryAttempt()).isTrue();
        }
    }

    @Test
    void attemptsDuringTheWaitDoNotMakeItLonger() {
        fiveWrong();
        for (int i = 0; i < 100; i++) {
            attempts.tryAttempt();
        }
        assertThat(attempts.secondsToWait()).isEqualTo(5);
    }

    @Test
    void theRightPasswordOrAQuietWhileForgetsTheWrongOnes() {
        fiveWrong();
        attempts.succeeded();
        fiveWrong();
        now = now.plus(Duration.ofMinutes(16));
        fiveWrong();
    }
}
