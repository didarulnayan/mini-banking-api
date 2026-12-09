package com.minibank.account;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Bank policy for accounts ({@code app.accounts.*} in application.yml).
 * Kept in configuration, not code, because these are business decisions that
 * change without a code change (a bank raises limits, launches a new currency...).
 */
@Validated
@ConfigurationProperties(prefix = "app.accounts")
public record AccountProperties(
        @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
        @Min(1) @Max(20) int maxPerCustomer,
        @NotNull @Valid DailyTransferLimit dailyTransferLimit) {

    public record DailyTransferLimit(
            @NotNull @DecimalMin("0.01") BigDecimal savings,
            @NotNull @DecimalMin("0.01") BigDecimal current) {
    }

    public BigDecimal dailyTransferLimitFor(AccountType type) {
        return switch (type) {
            case SAVINGS -> dailyTransferLimit.savings();
            case CURRENT -> dailyTransferLimit.current();
        };
    }
}
