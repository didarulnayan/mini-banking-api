package com.minibank.transaction.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TransferRequest(

        @Schema(example = "1234567890128", description = "Your account the money leaves")
        @NotBlank(message = "Source account is required")
        @Pattern(regexp = "[1-9]\\d{12}", message = "Account number must be 13 digits")
        String fromAccount,

        @Schema(example = "9876543210982", description = "Any customer's account the money goes to")
        @NotBlank(message = "Destination account is required")
        @Pattern(regexp = "[1-9]\\d{12}", message = "Account number must be 13 digits")
        String toAccount,

        @Schema(example = "250.00")
        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
        @DecimalMax(value = "1000000000.00", message = "Amount is too large")
        @Digits(integer = 10, fraction = 2, message = "Amount can have at most 2 decimal places")
        BigDecimal amount,

        @Schema(example = "Rent for December")
        @Size(max = 140, message = "Description must be at most 140 characters")
        String description) {
}
