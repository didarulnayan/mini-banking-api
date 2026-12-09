package com.minibank.account;

import org.springframework.http.HttpStatus;

import com.minibank.common.exception.BusinessException;

public class InsufficientFundsException extends BusinessException {

    public InsufficientFundsException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "INSUFFICIENT_FUNDS",
                "The account balance is too low for this amount");
    }
}
