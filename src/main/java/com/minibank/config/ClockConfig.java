package com.minibank.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes the system clock as a bean. Code that needs "now" asks for a {@link Clock}
 * instead of calling {@code Instant.now()} directly, so tests can pass a fixed clock.
 * This becomes important for token expiry now and daily transfer limits in Part 3.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
