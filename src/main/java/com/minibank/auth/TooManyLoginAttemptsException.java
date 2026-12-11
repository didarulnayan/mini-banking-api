package com.minibank.auth;

import com.minibank.common.exception.BusinessException;
import org.springframework.http.HttpStatus;

/** 429: too many failed sign-ins recently. The client is told how long to wait. */
public class TooManyLoginAttemptsException extends BusinessException {

    private final long retryAfterSeconds;

    public TooManyLoginAttemptsException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_LOGIN_ATTEMPTS",
                "Too many failed sign-in attempts. Try again later.");
        this.retryAfterSeconds = retryAfterSeconds;
        withDetail("retryAfterSeconds", retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
