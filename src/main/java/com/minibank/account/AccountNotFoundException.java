package com.minibank.account;

import com.minibank.common.exception.ResourceNotFoundException;

/**
 * Thrown both when the account does not exist AND when it belongs to someone else.
 * Answering 403 "not yours" would confirm that the account number exists, which helps
 * an attacker collect valid account numbers. 404 reveals nothing.
 */
public class AccountNotFoundException extends ResourceNotFoundException {

    public AccountNotFoundException() {
        super("ACCOUNT_NOT_FOUND", "Account not found");
    }
}
