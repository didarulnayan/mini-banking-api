package com.minibank.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Deliberately vague: we never say whether the email or the password was wrong,
 * so an attacker cannot use the login form to discover which emails are customers.
 */
public class InvalidCredentialsException extends BusinessException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password");
    }
}
