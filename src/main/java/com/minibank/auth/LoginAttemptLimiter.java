package com.minibank.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Slows down password guessing by counting FAILED sign-ins per email and per client IP.
 *
 * <p>How it works (a "fixed window" counter): each key remembers how many failures happened
 * since its window started. When the count reaches the limit, further attempts are refused
 * until the window ends. Successful sign-ins are never limited, so normal use is unaffected,
 * and a success clears that email's count.
 *
 * <p>Trade-offs, kept simple on purpose:
 * <ul>
 *   <li>Counters live in memory, so they reset on restart and are per instance. With several
 *       instances you would keep them in a shared store such as Redis.</li>
 *   <li>A per-email limit lets someone deliberately pause another person's sign-in for one
 *       window. The window is short (15 minutes by default) to keep that harmless.</li>
 * </ul>
 */
@Component
public class LoginAttemptLimiter {

    /** Above this many tracked keys, expired ones are cleared so memory can't grow forever. */
    private static final int PRUNE_THRESHOLD = 10_000;

    private final LoginRateLimitProperties properties;
    private final Clock clock;
    private final Map<String, Window> failures = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(LoginRateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** Throws if this email or IP has failed too often recently. */
    public void checkAllowed(String email, String ip) {
        Instant now = clock.instant();
        long waitEmail = secondsBlocked(emailKey(email), properties.maxFailuresPerEmail(), now);
        long waitIp = ip == null ? 0 : secondsBlocked(ipKey(ip), properties.maxFailuresPerIp(), now);
        long wait = Math.max(waitEmail, waitIp);
        if (wait > 0) {
            throw new TooManyLoginAttemptsException(wait);
        }
    }

    public void recordFailure(String email, String ip) {
        Instant now = clock.instant();
        increment(emailKey(email), now);
        if (ip != null) {
            increment(ipKey(ip), now);
        }
        if (failures.size() > PRUNE_THRESHOLD) {
            failures.values().removeIf(window -> window.expired(now, properties.window()));
        }
    }

    /** A correct password clears the email's failures (the IP count stays). */
    public void recordSuccess(String email) {
        failures.remove(emailKey(email));
    }

    private long secondsBlocked(String key, int max, Instant now) {
        Window window = failures.get(key);
        if (window == null || window.expired(now, properties.window()) || window.count() < max) {
            return 0;
        }
        Duration left = Duration.between(now, window.start().plus(properties.window()));
        return Math.max(1, (left.toMillis() + 999) / 1000); // round up, so clients never retry too early
    }

    private void increment(String key, Instant now) {
        failures.compute(key, (k, window) -> window == null || window.expired(now, properties.window())
                ? new Window(now, 1)
                : new Window(window.start(), window.count() + 1));
    }

    private static String emailKey(String email) {
        return "email:" + email;
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }

    private record Window(Instant start, int count) {
        boolean expired(Instant now, Duration length) {
            return !now.isBefore(start.plus(length));
        }
    }
}
