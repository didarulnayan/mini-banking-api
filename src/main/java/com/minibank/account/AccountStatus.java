package com.minibank.account;

/**
 * ACTIVE: normal use.
 * FROZEN: blocked by an administrator (Part 4); no money can move.
 * CLOSED: permanently closed by the customer; kept for history, never deleted.
 */
public enum AccountStatus {
    ACTIVE,
    FROZEN,
    CLOSED
}
