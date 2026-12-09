package com.minibank.transaction;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditEvent;
import com.minibank.audit.AuditService;
import com.minibank.audit.AuditTargetType;
import com.minibank.security.AuthenticatedUser;
import com.minibank.security.CurrentUser;
import com.minibank.transaction.dto.AmountRequest;
import com.minibank.transaction.dto.TransactionResponse;
import com.minibank.transaction.dto.TransferRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

/**
 * Money movement endpoints. Every call that moves money REQUIRES an Idempotency-Key header
 * (any unique string the client generates, typically a UUID). Sending the same request
 * again with the same key is safe: the original result comes back with the response header
 * {@code Idempotent-Replayed: true}, and no money moves a second time.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Transactions", description = "Deposits, withdrawals and transfers")
@SecurityRequirement(name = "bearerAuth")
public class TransactionController {

    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";
    private static final String KEY_REGEX = "[A-Za-z0-9_-]{8,100}";
    private static final String KEY_MESSAGE = "Idempotency-Key must be 8-100 letters, digits, '-' or '_'";
    private static final String ACCOUNT_REGEX = "[1-9]\\d{12}";
    private static final String ACCOUNT_MESSAGE = "Account number must be 13 digits";
    private static final String KEY_DOC = "Unique per operation; reuse it only to retry the same request";
    private static final String KEY_EXAMPLE = "3f1c2a9e-5b7d-4c1e-9a2f-6d8b0e4c7a11";

    private final TransactionService transactionService;
    private final AuditService auditService;

    public TransactionController(TransactionService transactionService, AuditService auditService) {
        this.transactionService = transactionService;
        this.auditService = auditService;
    }

    @Operation(summary = "Deposit money (customers: own accounts; admins: any account)")
    @PostMapping("/accounts/{accountNumber}/deposit")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<TransactionResponse> deposit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = ACCOUNT_REGEX, message = ACCOUNT_MESSAGE) String accountNumber,
            @Parameter(description = KEY_DOC, example = KEY_EXAMPLE)
            @RequestHeader(IDEMPOTENCY_HEADER) @Pattern(regexp = KEY_REGEX, message = KEY_MESSAGE) String idempotencyKey,
            @Valid @RequestBody AmountRequest request) {
        AuthenticatedUser caller = CurrentUser.from(jwt);
        return created(auditService.recordFailures(
                attempt(AuditAction.DEPOSIT, caller, accountNumber, request.amount()),
                () -> transactionService.deposit(caller, accountNumber, request, idempotencyKey)));
    }

    @Operation(summary = "Withdraw money from one of my accounts")
    @PostMapping("/accounts/{accountNumber}/withdraw")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<TransactionResponse> withdraw(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = ACCOUNT_REGEX, message = ACCOUNT_MESSAGE) String accountNumber,
            @Parameter(description = KEY_DOC, example = KEY_EXAMPLE)
            @RequestHeader(IDEMPOTENCY_HEADER) @Pattern(regexp = KEY_REGEX, message = KEY_MESSAGE) String idempotencyKey,
            @Valid @RequestBody AmountRequest request) {
        AuthenticatedUser caller = CurrentUser.from(jwt);
        return created(auditService.recordFailures(
                attempt(AuditAction.WITHDRAWAL, caller, accountNumber, request.amount()),
                () -> transactionService.withdraw(caller, accountNumber, request, idempotencyKey)));
    }

    @Operation(summary = "Transfer money from one of my accounts to any account")
    @PostMapping("/transfers")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<TransactionResponse> transfer(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = KEY_DOC, example = KEY_EXAMPLE)
            @RequestHeader(IDEMPOTENCY_HEADER) @Pattern(regexp = KEY_REGEX, message = KEY_MESSAGE) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        AuthenticatedUser caller = CurrentUser.from(jwt);
        return created(auditService.recordFailures(
                attempt(AuditAction.TRANSFER, caller, request.fromAccount(), request.amount())
                        .detail("to", request.toAccount()),
                () -> transactionService.transfer(caller, request, idempotencyKey)));
    }

    @Operation(summary = "Get one transaction (participants and admins only)")
    @GetMapping("/transactions/{reference}")
    public TransactionResponse getTransaction(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID reference) {
        return transactionService.getTransaction(CurrentUser.from(jwt), reference);
    }

    /** What gets audited if the request is rejected (successes are audited by the service). */
    private static AuditEvent attempt(AuditAction action, AuthenticatedUser caller, String account,
                                      java.math.BigDecimal amount) {
        return AuditEvent.of(action).actor(caller)
                .target(AuditTargetType.ACCOUNT, account)
                .detail("amount", amount);
    }

    /** 201 + Location of the transaction + whether this was a replay of an earlier request. */
    private static ResponseEntity<TransactionResponse> created(TransactionResult result) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/transactions/{reference}")
                .buildAndExpand(result.transaction().reference())
                .toUri();
        return ResponseEntity.created(location)
                .header(REPLAYED_HEADER, String.valueOf(result.replayed()))
                .body(result.transaction());
    }
}
