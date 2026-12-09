package com.minibank.account;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.minibank.account.dto.AccountResponse;
import com.minibank.account.dto.OpenAccountRequest;
import com.minibank.security.CurrentUser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

/**
 * Account endpoints. Who the caller is always comes from the token
 * ({@code @AuthenticationPrincipal Jwt}), never from the URL or body.
 *
 * <p>Path variables are validated by Spring MVC's built-in method validation: a
 * malformed account number gets a 400 before any database query runs. (Do not add
 * {@code @Validated} to this class: that switches to a different mechanism with a
 * different exception.)
 */
@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts", description = "Open, view and close your bank accounts")
@SecurityRequirement(name = "bearerAuth")
public class AccountController {

    private static final String ACCOUNT_NUMBER_REGEX = "[1-9]\\d{12}";
    private static final String ACCOUNT_NUMBER_MESSAGE = "Account number must be 13 digits";

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @Operation(summary = "Open a new savings or current account")
    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<AccountResponse> openAccount(@AuthenticationPrincipal Jwt jwt,
                                                       @Valid @RequestBody OpenAccountRequest request) {
        AccountResponse account = accountService.openAccount(CurrentUser.from(jwt), request);
        // 201 Created + a Location header pointing at the new resource (REST convention).
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{accountNumber}")
                .buildAndExpand(account.accountNumber())
                .toUri();
        return ResponseEntity.created(location).body(account);
    }

    @Operation(summary = "List my accounts")
    @GetMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<AccountResponse> myAccounts(@AuthenticationPrincipal Jwt jwt) {
        return accountService.listMyAccounts(CurrentUser.from(jwt));
    }

    @Operation(summary = "Get one account (customers: own accounts only; admins: any account)")
    @GetMapping("/{accountNumber}")
    public AccountResponse getAccount(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(example = "1234567890128")
            @PathVariable @Pattern(regexp = ACCOUNT_NUMBER_REGEX, message = ACCOUNT_NUMBER_MESSAGE)
            String accountNumber) {
        return accountService.getAccount(CurrentUser.from(jwt), accountNumber);
    }

    /**
     * Closing is an action, not a field edit, so it is modelled as
     * POST /accounts/{n}/close rather than PATCH {"status": "CLOSED"}. That keeps the
     * rules (zero balance, not frozen) in one server-side method that clients can't bypass.
     */
    @Operation(summary = "Close one of my accounts (balance must be zero)")
    @PostMapping("/{accountNumber}/close")
    @PreAuthorize("hasRole('CUSTOMER')")
    public AccountResponse closeAccount(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(example = "1234567890128")
            @PathVariable @Pattern(regexp = ACCOUNT_NUMBER_REGEX, message = ACCOUNT_NUMBER_MESSAGE)
            String accountNumber) {
        return accountService.closeAccount(CurrentUser.from(jwt), accountNumber);
    }
}
