package com.minibank.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for expected, rule-based failures ("email already registered",
 * later "insufficient funds"). Each subclass carries the HTTP status and a stable
 * machine-readable code that API clients can rely on.
 * The GlobalExceptionHandler turns these into JSON error responses.
 */
public abstract class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected BusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
