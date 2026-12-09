package com.minibank.account;

/**
 * SAVINGS: for keeping money; lower daily transfer limit.
 * CURRENT: for frequent everyday transactions (e.g. a business); higher limit.
 * The limits themselves live in configuration (app.accounts.daily-transfer-limit).
 */
public enum AccountType {
    SAVINGS,
    CURRENT
}
