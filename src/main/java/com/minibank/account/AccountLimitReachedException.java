package com.minibank.account;

import org.springframework.http.HttpStatus;

import com.minibank.common.exception.BusinessException;

/** 422 Unprocessable Content: the request is well-formed but breaks a business rule. */
public class AccountLimitReachedException extends BusinessException {

    public AccountLimitReachedException(int maxAccounts) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "ACCOUNT_LIMIT_REACHED",
                "A customer can have at most " + maxAccounts + " open accounts");
    }
}
