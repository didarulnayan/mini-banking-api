package com.minibank.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    /** A clock the test can move forward. */
    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-11T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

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
    }

    private final TestClock clock = new TestClock();
    private final LoginAttemptLimiter limiter =
            new LoginAttemptLimiter(new LoginRateLimitProperties(3, 5, Duration.ofMinutes(15)), clock);

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(email, ip);
        }
    }

    @Test
    void pausesAnEmailAfterTooManyFailuresAndSaysHowLongToWait() {
        fail("a@x.test", "1.1.1.1", 3);
        clock.advance(Duration.ofMinutes(5));

        assertThatThrownBy(() -> limiter.checkAllowed("a@x.test", "2.2.2.2"))
                .isInstanceOfSatisfying(TooManyLoginAttemptsException.class,
                        e -> assertThat(e.getRetryAfterSeconds()).isEqualTo(600));
    }

    @Test
    void allowsAgainOnceTheWindowHasPassed() {
        fail("a@x.test", "1.1.1.1", 3);
        clock.advance(Duration.ofMinutes(15));

        assertThatCode(() -> limiter.checkAllowed("a@x.test", "1.1.1.1")).doesNotThrowAnyException();
    }

    @Test
    void belowTheLimitNothingIsBlocked() {
        fail("a@x.test", "1.1.1.1", 2);

        assertThatCode(() -> limiter.checkAllowed("a@x.test", "1.1.1.1")).doesNotThrowAnyException();
    }

    @Test
    void pausesAnIpThatTriesManyDifferentEmails() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure("user" + i + "@x.test", "6.6.6.6");
        }

        assertThatThrownBy(() -> limiter.checkAllowed("fresh@x.test", "6.6.6.6"))
                .isInstanceOf(TooManyLoginAttemptsException.class);
        assertThatCode(() -> limiter.checkAllowed("fresh@x.test", "7.7.7.7")).doesNotThrowAnyException();
    }

    @Test
    void aSuccessfulSignInClearsTheEmailCount() {
        fail("a@x.test", "1.1.1.1", 2);
        limiter.recordSuccess("a@x.test");
        fail("a@x.test", "1.1.1.1", 2);

        assertThatCode(() -> limiter.checkAllowed("a@x.test", "1.1.1.1")).doesNotThrowAnyException();
    }

    @Test
    void worksWithoutAnIpOutsideHttpRequests() {
        fail("a@x.test", null, 3);

        assertThatThrownBy(() -> limiter.checkAllowed("a@x.test", null))
                .isInstanceOf(TooManyLoginAttemptsException.class);
    }
}
