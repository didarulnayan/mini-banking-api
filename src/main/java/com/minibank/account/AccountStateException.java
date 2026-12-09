package com.minibank.account;

import org.springframework.http.HttpStatus;

import com.minibank.common.exception.BusinessException;

/**
 * The request is valid, but the account's current state does not allow it
 * (HTTP 409 Conflict). Static factory methods give each case a clear name and a
 * stable error code. Part 3 reuses {@link #frozen()} and {@link #closed()}.
 */
public class AccountStateException extends BusinessException {

    private AccountStateException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }

    public static AccountStateException balanceNotZero() {
        return new AccountStateException("ACCOUNT_BALANCE_NOT_ZERO",
                "An account can only be closed when its balance is zero");
    }

    public static AccountStateException closed() {
        return new AccountStateException("ACCOUNT_CLOSED", "This account is closed");
    }

    public static AccountStateException notFrozen() {
        return new AccountStateException("ACCOUNT_NOT_FROZEN", "This account is not frozen");
    }

    public static AccountStateException frozen() {
        return new AccountStateException("ACCOUNT_FROZEN",
                "This account is frozen. Please contact the bank.");
    }
}
