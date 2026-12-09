package com.minibank.admin;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.minibank.account.AccountStatus;
import com.minibank.account.AdminAccountService;
import com.minibank.account.dto.AdminAccountResponse;
import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditService;
import com.minibank.common.dto.PageResponse;
import com.minibank.common.dto.ReasonRequest;
import com.minibank.security.AuthenticatedUser;
import com.minibank.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/v1/admin/accounts")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Administrator operations")
@SecurityRequirement(name = "bearerAuth")
public class AdminAccountController {

    private static final String ACCOUNT_REGEX = "[1-9]\\d{12}";
    private static final String ACCOUNT_MESSAGE = "Account number must be 13 digits";

    private final AdminAccountService adminAccountService;
    private final AuditService auditService;

    public AdminAccountController(AdminAccountService adminAccountService, AuditService auditService) {
        this.adminAccountService = adminAccountService;
        this.auditService = auditService;
    }

    @Operation(summary = "Search all accounts (newest first)")
    @GetMapping
    public PageResponse<AdminAccountResponse> search(
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) Long ownerId,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return adminAccountService.search(status, ownerId, pageable);
    }

    @Operation(summary = "Freeze an account: blocks all deposits, withdrawals and transfers")
    @PostMapping("/{accountNumber}/freeze")
    public AdminAccountResponse freeze(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(example = "1234567890128")
            @PathVariable @Pattern(regexp = ACCOUNT_REGEX, message = ACCOUNT_MESSAGE) String accountNumber,
            @Valid @RequestBody ReasonRequest request) {
        AuthenticatedUser admin = CurrentUser.from(jwt);
        return auditService.recordFailures(
                AdminAccountService.event(AuditAction.ACCOUNT_FROZEN, admin, accountNumber, request.reason()),
                () -> adminAccountService.freeze(admin, accountNumber, request.reason()));
    }

    @Operation(summary = "Unfreeze a frozen account")
    @PostMapping("/{accountNumber}/unfreeze")
    public AdminAccountResponse unfreeze(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(example = "1234567890128")
            @PathVariable @Pattern(regexp = ACCOUNT_REGEX, message = ACCOUNT_MESSAGE) String accountNumber,
            @Valid @RequestBody ReasonRequest request) {
        AuthenticatedUser admin = CurrentUser.from(jwt);
        return auditService.recordFailures(
                AdminAccountService.event(AuditAction.ACCOUNT_UNFROZEN, admin, accountNumber, request.reason()),
                () -> adminAccountService.unfreeze(admin, accountNumber, request.reason()));
    }
}
