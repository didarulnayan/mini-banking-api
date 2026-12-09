package com.minibank.transaction.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of a deposit or withdrawal. {@code @Digits(fraction = 2)} rejects amounts like
 * 10.005: a bank never invents a rounding rule silently, it refuses the request.
 */
public record AmountRequest(

        @Schema(example = "1500.00")
        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
        @DecimalMax(value = "1000000000.00", message = "Amount is too large")
        @Digits(integer = 10, fraction = 2, message = "Amount can have at most 2 decimal places")
        BigDecimal amount,

        @Schema(example = "Salary")
        @Size(max = 140, message = "Description must be at most 140 characters")
        String description) {
}
