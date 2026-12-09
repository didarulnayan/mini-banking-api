package com.minibank.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class IdempotencyKeyTest {

    @Test
    void sameRequestWrittenDifferentlyGivesSameFingerprint() {
        IdempotencyKey a = IdempotencyKey.of("k-12345678", TransactionType.TRANSFER, "1", "2", new BigDecimal("100"), "Rent");
        IdempotencyKey b = IdempotencyKey.of("k-12345678", TransactionType.TRANSFER, "1", "2", new BigDecimal("100.00"), "Rent");

        assertThat(a.requestHash()).isEqualTo(b.requestHash()).hasSize(64);
    }

    @Test
    void anyDifferenceInTheRequestChangesTheFingerprint() {
        IdempotencyKey base = IdempotencyKey.of("k-12345678", TransactionType.TRANSFER, "1", "2", new BigDecimal("100"), "Rent");

        assertThat(IdempotencyKey.of("k-12345678", TransactionType.TRANSFER, "1", "2", new BigDecimal("100.01"), "Rent").requestHash())
                .isNotEqualTo(base.requestHash());
        assertThat(IdempotencyKey.of("k-12345678", TransactionType.TRANSFER, "1", "3", new BigDecimal("100"), "Rent").requestHash())
                .isNotEqualTo(base.requestHash());
        assertThat(IdempotencyKey.of("k-12345678", TransactionType.WITHDRAWAL, "1", null, new BigDecimal("100"), "Rent").requestHash())
                .isNotEqualTo(base.requestHash());
        assertThat(IdempotencyKey.of("k-12345678", TransactionType.TRANSFER, "1", "2", new BigDecimal("100"), null).requestHash())
                .isNotEqualTo(base.requestHash());
    }
}
