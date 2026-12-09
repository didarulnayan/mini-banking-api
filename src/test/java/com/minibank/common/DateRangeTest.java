package com.minibank.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.minibank.common.exception.InvalidRequestException;

class DateRangeTest {

    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    /** 9 Dec 2026, 02:00 in Dhaka (still 8 Dec in UTC). */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-08T20:00:00Z"), ZoneOffset.UTC);

    @Test
    void inclusiveLocalDaysBecomeAHalfOpenUtcRange() {
        DateRange range = DateRange.of(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), DHAKA, CLOCK);

        assertThat(range.from()).isEqualTo(Instant.parse("2026-11-30T18:00:00Z"));       // 1 Dec 00:00 Dhaka
        assertThat(range.toExclusive()).isEqualTo(Instant.parse("2026-12-07T18:00:00Z")); // 8 Dec 00:00 Dhaka
    }

    @Test
    void missingEndMeansTodayInTheBankTimeZone() {
        DateRange range = DateRange.of(null, null, DHAKA, CLOCK);

        assertThat(range.toExclusive()).isEqualTo(Instant.parse("2026-12-09T18:00:00Z")); // end of 9 Dec in Dhaka
        assertThat(range.from()).isBefore(Instant.parse("2001-01-01T00:00:00Z"));
    }

    @Test
    void startAfterEndIsRejected() {
        assertThatThrownBy(() -> DateRange.of(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 1), DHAKA, CLOCK))
                .isInstanceOf(InvalidRequestException.class)
                .extracting("code").isEqualTo("INVALID_DATE_RANGE");
    }
}
