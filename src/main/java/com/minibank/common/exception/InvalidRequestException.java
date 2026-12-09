package com.minibank.common.exception;

import org.springframework.http.HttpStatus;

/** A request whose parts are each valid but don't make sense together (HTTP 400). */
public class InvalidRequestException extends BusinessException {

    public InvalidRequestException(String code, String message) {
        super(HttpStatus.BAD_REQUEST, code, message);
    }
}
