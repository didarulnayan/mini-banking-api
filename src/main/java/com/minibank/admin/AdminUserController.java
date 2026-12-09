package com.minibank.admin;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditService;
import com.minibank.common.dto.PageResponse;
import com.minibank.common.dto.ReasonRequest;
import com.minibank.security.AuthenticatedUser;
import com.minibank.security.CurrentUser;
import com.minibank.user.UserService;
import com.minibank.user.dto.UserResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

/**
 * Admin-only endpoints. Protected twice ("defence in depth"):
 * 1. SecurityConfig blocks /api/v1/admin/** for anyone without ROLE_ADMIN.
 * 2. @PreAuthorize checks again, so moving this controller to another URL later
 *    cannot silently make it public.
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Administrator operations")
@SecurityRequirement(name = "bearerAuth")
public class AdminUserController {

    private final UserService userService;
    private final AuditService auditService;

    public AdminUserController(UserService userService, AuditService auditService) {
        this.userService = userService;
        this.auditService = auditService;
    }

    @Operation(summary = "List all users (paginated)")
    @GetMapping
    public PageResponse<UserResponse> listUsers(
            @ParameterObject // show page, size and sort as separate query parameters in Swagger
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return userService.listUsers(pageable);
    }

    @Operation(summary = "Disable a user: no more logins or money movement")
    @PostMapping("/{userId}/disable")
    public UserResponse disable(@AuthenticationPrincipal Jwt jwt,
                                @PathVariable @Positive Long userId,
                                @Valid @RequestBody ReasonRequest request) {
        AuthenticatedUser admin = CurrentUser.from(jwt);
        return auditService.recordFailures(
                UserService.event(AuditAction.USER_DISABLED, admin, userId, request.reason()),
                () -> userService.disableUser(admin, userId, request.reason()));
    }

    @Operation(summary = "Re-enable a disabled user")
    @PostMapping("/{userId}/enable")
    public UserResponse enable(@AuthenticationPrincipal Jwt jwt,
                               @PathVariable @Positive Long userId,
                               @Valid @RequestBody ReasonRequest request) {
        AuthenticatedUser admin = CurrentUser.from(jwt);
        return auditService.recordFailures(
                UserService.event(AuditAction.USER_ENABLED, admin, userId, request.reason()),
                () -> userService.enableUser(admin, userId, request.reason()));
    }
}
