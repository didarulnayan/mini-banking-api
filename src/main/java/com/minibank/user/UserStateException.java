package com.minibank.user;

import org.springframework.http.HttpStatus;

import com.minibank.common.exception.BusinessException;

public class UserStateException extends BusinessException {

    private UserStateException(HttpStatus status, String code, String message) {
        super(status, code, message);
    }

    public static UserStateException alreadyDisabled() {
        return new UserStateException(HttpStatus.CONFLICT, "USER_ALREADY_DISABLED", "This user is already disabled");
    }

    public static UserStateException alreadyActive() {
        return new UserStateException(HttpStatus.CONFLICT, "USER_ALREADY_ACTIVE", "This user is already active");
    }

    /** An admin disabling their own account could leave the bank with no admin at all. */
    public static UserStateException cannotDisableSelf() {
        return new UserStateException(HttpStatus.UNPROCESSABLE_CONTENT, "CANNOT_DISABLE_SELF",
                "Administrators cannot disable their own account");
    }
}
