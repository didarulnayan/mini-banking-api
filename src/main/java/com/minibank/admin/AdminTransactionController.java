package com.minibank.admin;

import java.time.LocalDate;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditLogResponse;
import com.minibank.audit.AuditOutcome;
import com.minibank.audit.AuditQueryService;
import com.minibank.common.dto.PageResponse;
import com.minibank.transaction.AdminTransactionService;
import com.minibank.transaction.TransactionType;
import com.minibank.transaction.dto.AdminTransactionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;

/** Read-only, bank-wide views: every transaction and the audit trail. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Administrator operations")
@SecurityRequirement(name = "bearerAuth")
public class AdminTransactionController {

    private final AdminTransactionService adminTransactionService;
    private final AuditQueryService auditQueryService;

    public AdminTransactionController(AdminTransactionService adminTransactionService,
                                      AuditQueryService auditQueryService) {
        this.adminTransactionService = adminTransactionService;
        this.auditQueryService = auditQueryService;
    }

    @Operation(summary = "Search all transactions (newest first)")
    @GetMapping("/transactions")
    public PageResponse<AdminTransactionResponse> transactions(
            @Parameter(description = "Only transactions in or out of this account")
            @RequestParam(required = false) @Pattern(regexp = "[1-9]\\d{12}", message = "Account number must be 13 digits")
            String accountNumber,
            @RequestParam(required = false) TransactionType type,
            @Parameter(example = "2026-12-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return adminTransactionService.search(accountNumber, type, from, to, pageable);
    }

    @Operation(summary = "Search the audit log (newest first)")
    @GetMapping("/audit-logs")
    public PageResponse<AuditLogResponse> auditLogs(
            @RequestParam(required = false) Long actorUserId,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) AuditOutcome outcome,
            @Parameter(description = "Account number, transaction reference or user id")
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @ParameterObject @PageableDefault(size = 50) Pageable pageable) {
        return auditQueryService.search(actorUserId, action, outcome, targetId, from, to, pageable);
    }
}
