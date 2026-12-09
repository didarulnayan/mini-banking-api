package com.minibank.transaction;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * The client's Idempotency-Key header plus a fingerprint (SHA-256) of the request it was
 * sent with.
 *
 * <p>Why: networks fail. A mobile app sends "transfer 500", the connection drops before
 * the answer arrives, and the app retries. Without protection the customer pays twice.
 * With an idempotency key the server recognises the retry and returns the original
 * result instead of moving money again.
 *
 * <p>The fingerprint catches a different mistake: the same key reused for a different
 * request (another amount or account). That is refused instead of silently returning
 * the old, unrelated result.
 */
public record IdempotencyKey(String key, String requestHash) {

    public IdempotencyKey {
        Objects.requireNonNull(key);
        Objects.requireNonNull(requestHash);
    }

    public static IdempotencyKey of(String key, TransactionType type, String sourceAccount,
                                    String destinationAccount, BigDecimal amount, String description) {
        String canonical = String.join("|",
                type.name(),
                nullToEmpty(sourceAccount),
                nullToEmpty(destinationAccount),
                amount.setScale(2).toPlainString(),   // 100, 100.0 and 100.00 are the same request
                nullToEmpty(description));
        return new IdempotencyKey(key, sha256(canonical));
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
