package com.minibank.transaction;

import com.minibank.common.exception.ResourceNotFoundException;

/** Not found, or not visible to the caller: both look the same from outside. */
public class TransactionNotFoundException extends ResourceNotFoundException {

    public TransactionNotFoundException() {
        super("TRANSACTION_NOT_FOUND", "Transaction not found");
    }
}
