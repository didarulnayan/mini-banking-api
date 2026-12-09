package com.minibank.common.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends BusinessException {

    public ResourceNotFoundException(String message) {
        this("NOT_FOUND", message);
    }

    /** For subclasses that want a more specific code, e.g. ACCOUNT_NOT_FOUND. */
    protected ResourceNotFoundException(String code, String message) {
        super(HttpStatus.NOT_FOUND, code, message);
    }
}
