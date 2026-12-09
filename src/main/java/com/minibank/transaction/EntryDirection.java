package com.minibank.transaction;

/**
 * Double-entry direction. For a customer account: CREDIT = money in, DEBIT = money out.
 * In every transaction the DEBIT total equals the CREDIT total.
 */
public enum EntryDirection {
    DEBIT,
    CREDIT
}
