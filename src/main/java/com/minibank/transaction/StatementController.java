package com.minibank.transaction;

import java.time.LocalDate;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.minibank.common.dto.PageResponse;
import com.minibank.security.CurrentUser;
import com.minibank.transaction.dto.MiniStatementResponse;
import com.minibank.transaction.dto.StatementLine;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/v1/accounts/{accountNumber}")
@Tag(name = "Statements", description = "Transaction history and mini statements")
@SecurityRequirement(name = "bearerAuth")
public class StatementController {

    private static final String ACCOUNT_REGEX = "[1-9]\\d{12}";
    private static final String ACCOUNT_MESSAGE = "Account number must be 13 digits";

    private final StatementService statementService;

    public StatementController(StatementService statementService) {
        this.statementService = statementService;
    }

    @Operation(summary = "Transaction history of an account (owner or admin), newest first")
    @GetMapping("/transactions")
    public PageResponse<StatementLine> history(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(example = "1234567890128")
            @PathVariable @Pattern(regexp = ACCOUNT_REGEX, message = ACCOUNT_MESSAGE) String accountNumber,
            @Parameter(description = "First day, inclusive (bank time zone)", example = "2026-12-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day, inclusive (bank time zone)", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return statementService.history(CurrentUser.from(jwt), accountNumber, from, to, pageable);
    }

    @Operation(summary = "Mini statement: current balance and the last 10 transactions")
    @GetMapping("/mini-statement")
    public MiniStatementResponse miniStatement(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(example = "1234567890128")
            @PathVariable @Pattern(regexp = ACCOUNT_REGEX, message = ACCOUNT_MESSAGE) String accountNumber) {
        return statementService.miniStatement(CurrentUser.from(jwt), accountNumber);
    }
}
