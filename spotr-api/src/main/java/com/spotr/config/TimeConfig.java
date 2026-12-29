package com.spotr.config;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Where "now" comes from. Services ask for the {@link Clock} instead of calling LocalDate.now() directly,
 * so a test can hand them a fixed clock and know exactly what "today" is.
 */
@Configuration
public class TimeConfig {

    // shortcut: every gym is Asia/Kolkata (PRD-001 fixes gyms.timezone); read the gym's own timezone when that changes.
    public static final ZoneId GYM_ZONE = ZoneId.of("Asia/Kolkata");

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Today's date at the gym. Membership dates are local dates, never taken from a UTC timestamp (ARCHITECTURE.md §5). */
    public static LocalDate gymToday(Clock clock) {
        return LocalDate.ofInstant(clock.instant(), GYM_ZONE);
    }
}
