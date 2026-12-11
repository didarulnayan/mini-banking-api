package com.minibank.auth;

import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditEvent;
import com.minibank.audit.AuditService;
import com.minibank.audit.AuditTargetType;
import com.minibank.auth.dto.AuthResponse;
import com.minibank.auth.dto.LoginRequest;
import com.minibank.auth.dto.RegisterRequest;
import com.minibank.common.ClientIp;
import com.minibank.common.exception.EmailAlreadyRegisteredException;
import com.minibank.common.exception.InvalidCredentialsException;
import com.minibank.security.TokenService;
import com.minibank.security.TokenService.IssuedToken;
import com.minibank.user.Role;
import com.minibank.user.User;
import com.minibank.user.UserRepository;
import com.minibank.user.dto.UserResponse;

/**
 * Business logic for signing up and logging in. Controllers stay thin and call this.
 *
 * <p>Dependencies arrive through the constructor (constructor injection): Spring sees
 * that this @Service needs a UserRepository, a PasswordEncoder and a TokenService,
 * creates those first and passes them in. Nothing here uses {@code new} for them.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final AuditService auditService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    /**
     * A real BCrypt hash of a random value. When someone logs in with an unknown email
     * we still run one BCrypt check against this, so the response takes the same time
     * as for a real customer. Otherwise response time would reveal which emails exist.
     */
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       TokenService tokenService,
                       AuditService auditService,
                       LoginAttemptLimiter loginAttemptLimiter) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.auditService = auditService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** New sign-ups are always CUSTOMERs. Admins are never created through this endpoint. */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = User.normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User user = new User(request.fullName(), email, passwordHash, Role.CUSTOMER);

        try {
            // saveAndFlush sends the INSERT now, so a unique-index violation surfaces here.
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups with the same email at the same moment: both passed the
            // exists check, but the database unique index lets only one win.
            throw new EmailAlreadyRegisteredException();
        }

        auditService.record(AuditEvent.of(AuditAction.USER_REGISTERED)
                .actor(user).target(AuditTargetType.USER, user.getId()));
        log.info("Registered new customer userId={}", user.getId());
        return UserResponse.from(user);
    }

    /**
     * {@code noRollbackFor}: a failed login throws, but the LOGIN_FAILED audit row written
     * just before must still be committed. That row is how brute-force attempts are spotted.
     * The same applies when the rate limiter refuses the attempt.
     */
    @Transactional(noRollbackFor = {InvalidCredentialsException.class, TooManyLoginAttemptsException.class})
    public AuthResponse login(LoginRequest request) {
        String email = User.normalizeEmail(request.email());
        String ip = ClientIp.current();
        try {
            // Checked before the password, so a paused attacker learns nothing from guesses.
            loginAttemptLimiter.checkAllowed(email, ip);
        } catch (TooManyLoginAttemptsException e) {
            log.warn("Sign-in refused by rate limiter");
            auditService.recordRejected(AuditEvent.of(AuditAction.LOGIN_FAILED)
                    .detail("email", email)
                    .detail("reason", "RATE_LIMITED"), e.getCode());
            throw e;
        }
        Optional<User> found = userRepository.findByEmail(email);

        String hashToCheck = found.map(User::getPasswordHash).orElse(dummyPasswordHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hashToCheck);

        if (found.isEmpty() || !passwordMatches || !found.get().isActive()) {
            log.warn("Failed login attempt");
            loginAttemptLimiter.recordFailure(email, ip);
            auditService.recordRejected(AuditEvent.of(AuditAction.LOGIN_FAILED)
                    .target(AuditTargetType.USER, found.map(User::getId).orElse(null))
                    .detail("email", email)
                    .detail("reason", found.isEmpty() ? "UNKNOWN_EMAIL"
                            : passwordMatches ? "USER_DISABLED" : "WRONG_PASSWORD"),
                    "INVALID_CREDENTIALS");
            throw new InvalidCredentialsException();
        }

        User user = found.get();
        loginAttemptLimiter.recordSuccess(email);
        IssuedToken token = tokenService.issue(user);
        auditService.record(AuditEvent.of(AuditAction.LOGIN_SUCCEEDED)
                .actor(user).target(AuditTargetType.USER, user.getId()));
        log.info("User logged in userId={}", user.getId());
        return AuthResponse.bearer(token.value(), token.expiresInSeconds(), token.expiresAt());
    }
}
