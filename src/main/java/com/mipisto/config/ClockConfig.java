package com.mipisto.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * The one source of "now" for the whole app. Fixed to the bank's time zone (not the computer's), so "today",
 * the sync window and the current month never slip a day when the app runs on a UTC machine.
 * Tests replace it with {@link Clock#fixed}.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock(@Value("${mipisto.time-zone:Europe/Madrid}") String timeZone) {
        return Clock.system(ZoneId.of(timeZone));
    }
}
