package com.minibank.common.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * Base class for expected, rule-based failures ("email already registered",
 * "insufficient funds"). Each subclass carries the HTTP status and a stable
 * machine-readable code that API clients can rely on, plus optional extra details
 * (for example the remaining daily limit) that are added to the JSON error.
 * The GlobalExceptionHandler turns these into JSON error responses.
 */
public abstract class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, Object> details = new LinkedHashMap<>();

    protected BusinessException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /** Adds a field to the error response, e.g. {@code "remainingToday": 1500.00}. */
    protected BusinessException withDetail(String name, Object value) {
        details.put(name, value);
        return this;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public Map<String, Object> getDetails() {
        return Collections.unmodifiableMap(details);
    }
}
