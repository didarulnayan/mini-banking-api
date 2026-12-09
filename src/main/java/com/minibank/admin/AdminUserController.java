package com.minibank.admin;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.minibank.common.dto.PageResponse;
import com.minibank.user.UserService;
import com.minibank.user.dto.UserResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Admin-only endpoints. Protected twice ("defence in depth"):
 * 1. SecurityConfig blocks /api/v1/admin/** for anyone without ROLE_ADMIN.
 * 2. @PreAuthorize checks again, so moving this controller to another URL later
 *    cannot silently make it public.
 * Part 4 adds search, account freezing and audit logs here.
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin", description = "Administrator operations")
@SecurityRequirement(name = "bearerAuth")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "List all users (paginated)")
    @GetMapping
    public PageResponse<UserResponse> listUsers(
            @ParameterObject // show page, size and sort as separate query parameters in Swagger
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return userService.listUsers(pageable);
    }
}
