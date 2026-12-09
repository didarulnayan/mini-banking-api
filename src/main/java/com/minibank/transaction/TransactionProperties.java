package com.minibank.transaction;

import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;

/**
 * {@code app.transactions.*}. The business time zone decides when "today" starts and ends
 * for daily limits. A customer in Dhaka expects the limit to reset at local midnight,
 * not at midnight UTC (06:00 in Dhaka). Timestamps themselves are always stored in UTC.
 */
@Validated
@ConfigurationProperties(prefix = "app.transactions")
public record TransactionProperties(@NotNull ZoneId businessTimeZone) {
}
