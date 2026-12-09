package com.minibank.transaction;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;

import com.minibank.common.exception.BusinessException;

/**
 * Money-movement requests that are well-formed but break a banking rule (HTTP 422).
 * One class with named factory methods keeps every rule's code and message in one place.
 */
public class TransactionRuleException extends BusinessException {

    private TransactionRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, code, message);
    }

    public static TransactionRuleException sameAccount() {
        return new TransactionRuleException("SAME_ACCOUNT_TRANSFER",
                "Source and destination accounts must be different");
    }

    public static TransactionRuleException destinationNotFound() {
        return new TransactionRuleException("DESTINATION_ACCOUNT_NOT_FOUND",
                "The destination account does not exist");
    }

    /** Deliberately does not say whether the recipient's account is frozen or closed. */
    public static TransactionRuleException destinationUnavailable() {
        return new TransactionRuleException("DESTINATION_ACCOUNT_UNAVAILABLE",
                "The destination account cannot receive money");
    }

    public static TransactionRuleException currencyMismatch() {
        return new TransactionRuleException("CURRENCY_MISMATCH",
                "Both accounts must use the same currency");
    }

    public static TransactionRuleException dailyLimitExceeded(BigDecimal limit, BigDecimal usedToday) {
        TransactionRuleException ex = new TransactionRuleException("DAILY_LIMIT_EXCEEDED",
                "This transfer would exceed the account's daily transfer limit");
        ex.withDetail("dailyLimit", limit);
        ex.withDetail("usedToday", usedToday);
        ex.withDetail("remainingToday", limit.subtract(usedToday).max(BigDecimal.ZERO));
        return ex;
    }

    public static TransactionRuleException idempotencyKeyReused() {
        return new TransactionRuleException("IDEMPOTENCY_KEY_REUSED",
                "This Idempotency-Key was already used for a different request");
    }
}
