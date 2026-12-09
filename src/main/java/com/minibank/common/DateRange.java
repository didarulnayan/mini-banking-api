package com.minibank.common;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import com.minibank.common.exception.InvalidRequestException;

/**
 * Turns the calendar dates a person types ("1 to 7 December") into the exact instants
 * the database stores, in the bank's time zone. {@code to} is inclusive for people, so
 * the range ends at the START of the following day: [from 00:00, (to + 1) 00:00).
 */
public record DateRange(Instant from, Instant toExclusive) {

    /** Used when no start date is given: before any data in this system can exist. */
    static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);

    public static DateRange of(LocalDate from, LocalDate to, ZoneId zone, Clock clock) {
        LocalDate start = from != null ? from : EARLIEST;
        LocalDate end = to != null ? to : LocalDate.now(clock.withZone(zone));
        if (start.isAfter(end)) {
            throw new InvalidRequestException("INVALID_DATE_RANGE", "'from' must not be after 'to'");
        }
        return new DateRange(start.atStartOfDay(zone).toInstant(), end.plusDays(1).atStartOfDay(zone).toInstant());
    }
}
