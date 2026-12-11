package com.minibank.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.minibank.auth.dto.AuthResponse;
import com.minibank.auth.dto.LoginRequest;
import com.minibank.auth.dto.RegisterRequest;
import com.minibank.common.exception.EmailAlreadyRegisteredException;
import com.minibank.common.exception.InvalidCredentialsException;
import com.minibank.security.TokenService;
import com.minibank.security.TokenService.IssuedToken;
import com.minibank.user.Role;
import com.minibank.user.User;
import com.minibank.user.UserRepository;
import com.minibank.user.dto.UserResponse;

/**
 * Unit test: AuthService alone, with its database dependency replaced by a Mockito
 * "mock" (a fake object whose answers we script). No Spring, no database: runs in ms.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private TokenService tokenService;

    @Mock
    private com.minibank.audit.AuditService auditService;

    @Mock
    private LoginAttemptLimiter loginAttemptLimiter;

    // A real encoder at the lowest cost (4) so tests stay fast.
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, tokenService, auditService, loginAttemptLimiter);
    }

    @Test
    void register_storesNormalizedEmailAndHashedPasswordAsCustomer() {
        when(userRepository.existsByEmail("ayesha@example.com")).thenReturn(false);

        UserResponse response = authService.register(
                new RegisterRequest("  Ayesha Rahman ", " Ayesha@Example.COM ", "Str0ngPassw0rd"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        User user = saved.getValue();

        assertThat(user.getEmail()).isEqualTo("ayesha@example.com");
        assertThat(user.getFullName()).isEqualTo("Ayesha Rahman");
        assertThat(user.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(user.getPasswordHash()).isNotEqualTo("Str0ngPassw0rd");
        assertThat(passwordEncoder.matches("Str0ngPassw0rd", user.getPasswordHash())).isTrue();
        assertThat(response.email()).isEqualTo("ayesha@example.com");
    }

    @Test
    void register_rejectsEmailThatAlreadyExists() {
        when(userRepository.existsByEmail("ayesha@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Ayesha", "ayesha@example.com", "Str0ngPassw0rd")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);

        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_turnsConcurrentDuplicateIntoConflict() {
        when(userRepository.existsByEmail("ayesha@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_users_email"));

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("Ayesha", "ayesha@example.com", "Str0ngPassw0rd")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void login_returnsTokenForCorrectPassword() {
        User user = new User("Ayesha", "ayesha@example.com", passwordEncoder.encode("Str0ngPassw0rd"), Role.CUSTOMER);
        when(userRepository.findByEmail("ayesha@example.com")).thenReturn(Optional.of(user));
        Instant expiresAt = Instant.parse("2030-01-01T00:30:00Z");
        when(tokenService.issue(user)).thenReturn(new IssuedToken("signed.jwt.token", expiresAt, 1800));

        AuthResponse response = authService.login(new LoginRequest("AYESHA@example.com", "Str0ngPassw0rd"));

        assertThat(response.accessToken()).isEqualTo("signed.jwt.token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(1800);
    }

    @Test
    void login_rejectsWrongPassword() {
        User user = new User("Ayesha", "ayesha@example.com", passwordEncoder.encode("Str0ngPassw0rd"), Role.CUSTOMER);
        when(userRepository.findByEmail("ayesha@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("ayesha@example.com", "WrongPassw0rd")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(tokenService, never()).issue(any());
    }

    @Test
    void login_rejectsUnknownEmailWithSameError() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "Str0ngPassw0rd")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void login_failureIsAuditedAsRejectedWithoutRevealingItToTheClient() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("Nobody@Example.com", "Whatever1")))
                .isInstanceOf(InvalidCredentialsException.class);

        ArgumentCaptor<com.minibank.audit.AuditEvent> event = ArgumentCaptor.forClass(com.minibank.audit.AuditEvent.class);
        verify(auditService).recordRejected(event.capture(), eq("INVALID_CREDENTIALS"));
        assertThat(event.getValue().action()).isEqualTo(com.minibank.audit.AuditAction.LOGIN_FAILED);
        assertThat(event.getValue().details())
                .containsEntry("email", "nobody@example.com")
                .containsEntry("reason", "UNKNOWN_EMAIL");
    }

    @Test
    void login_countsFailuresAndClearsThemOnSuccess() {
        User user = new User("Ayesha", "ayesha@example.com", passwordEncoder.encode("Str0ngPassw0rd"), Role.CUSTOMER);
        when(userRepository.findByEmail("ayesha@example.com")).thenReturn(Optional.of(user));
        when(tokenService.issue(user)).thenReturn(new IssuedToken("t", Instant.parse("2030-01-01T00:30:00Z"), 1800));

        assertThatThrownBy(() -> authService.login(new LoginRequest("ayesha@example.com", "WrongPassw0rd")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(loginAttemptLimiter).recordFailure(eq("ayesha@example.com"), isNull()); // no HTTP request in a unit test

        authService.login(new LoginRequest("ayesha@example.com", "Str0ngPassw0rd"));
        verify(loginAttemptLimiter).recordSuccess("ayesha@example.com");
    }

    @Test
    void login_refusedByRateLimiterBeforeThePasswordIsCheckedAndIsAudited() {
        doThrow(new TooManyLoginAttemptsException(300)).when(loginAttemptLimiter).checkAllowed(eq("ayesha@example.com"), any());

        assertThatThrownBy(() -> authService.login(new LoginRequest("Ayesha@example.com", "Str0ngPassw0rd")))
                .isInstanceOf(TooManyLoginAttemptsException.class);

        verify(userRepository, never()).findByEmail(any());
        ArgumentCaptor<com.minibank.audit.AuditEvent> event = ArgumentCaptor.forClass(com.minibank.audit.AuditEvent.class);
        verify(auditService).recordRejected(event.capture(), eq("TOO_MANY_LOGIN_ATTEMPTS"));
        assertThat(event.getValue().details()).containsEntry("reason", "RATE_LIMITED");
    }
}
