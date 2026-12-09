package com.minibank.common.exception;

import org.springframework.http.HttpStatus;

/**
 * A JWT stays valid until it expires, even if the user is disabled in the meantime.
 * Operations that matter (like opening an account) re-check the user's status in the
 * database and throw this if the user is no longer active.
 */
public class UserNotActiveException extends BusinessException {

    public UserNotActiveException() {
        super(HttpStatus.FORBIDDEN, "USER_DISABLED", "Your user account is disabled");
    }
}
