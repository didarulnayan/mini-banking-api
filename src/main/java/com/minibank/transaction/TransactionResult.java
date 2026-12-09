package com.minibank.transaction;

import com.minibank.transaction.dto.TransactionResponse;

/**
 * What a money movement returns. {@code replayed} is true when the request was a retry
 * of an earlier one with the same Idempotency-Key: no money moved this time, and the
 * original result is returned.
 */
public record TransactionResult(TransactionResponse transaction, boolean replayed) {
}
