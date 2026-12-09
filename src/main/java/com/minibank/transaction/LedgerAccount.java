package com.minibank.transaction;

/**
 * Which "side" of the books a ledger entry belongs to.
 * CUSTOMER  : a real customer account (a row in the accounts table).
 * BANK_CASH : the bank's own cash. Deposits bring cash in; withdrawals pay it out.
 *             Having this side is what lets deposits and withdrawals balance too.
 */
public enum LedgerAccount {
    CUSTOMER,
    BANK_CASH
}
