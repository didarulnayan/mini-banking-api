package com.minibank.audit;

/** Everything the audit log records. Stored as text, so new values can be added safely. */
public enum AuditAction {
    USER_REGISTERED,
    LOGIN_SUCCEEDED,
    LOGIN_FAILED,
    ACCOUNT_OPENED,
    ACCOUNT_CLOSED,
    DEPOSIT,
    WITHDRAWAL,
    TRANSFER,
    ACCOUNT_FROZEN,
    ACCOUNT_UNFROZEN,
    USER_DISABLED,
    USER_ENABLED
}
