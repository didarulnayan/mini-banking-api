package com.minibank.user;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minibank.audit.AuditAction;
import com.minibank.audit.AuditEvent;
import com.minibank.audit.AuditService;
import com.minibank.audit.AuditTargetType;
import com.minibank.common.dto.PageResponse;
import com.minibank.common.exception.ResourceNotFoundException;
import com.minibank.security.AuthenticatedUser;
import com.minibank.user.dto.UserResponse;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final AuditService auditService;

    public UserService(UserRepository userRepository, AuditService auditService) {
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    /** Admin only (enforced in SecurityConfig and on the controller). */
    @Transactional(readOnly = true)
    public PageResponse<UserResponse> listUsers(Pageable pageable) {
        return PageResponse.from(userRepository.findAll(pageable), UserResponse::from);
    }

    /**
     * Takes effect immediately for logins and money movement (both re-check the status in
     * the database). Tokens already issued stay valid for reading until they expire
     * (at most JWT_EXPIRATION, 30 minutes by default).
     */
    @Transactional
    public UserResponse disableUser(AuthenticatedUser admin, Long userId, String reason) {
        if (admin.id().equals(userId)) {
            throw UserStateException.cannotDisableSelf();
        }
        User user = lockUser(userId);
        user.disable();
        auditService.record(event(AuditAction.USER_DISABLED, admin, userId, reason));
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse enableUser(AuthenticatedUser admin, Long userId, String reason) {
        User user = lockUser(userId);
        user.enable();
        auditService.record(event(AuditAction.USER_ENABLED, admin, userId, reason));
        return UserResponse.from(user);
    }

    public static AuditEvent event(AuditAction action, AuthenticatedUser admin, Long userId, String reason) {
        return AuditEvent.of(action).actor(admin)
                .target(AuditTargetType.USER, userId)
                .detail("reason", reason == null ? null : reason.strip());
    }

    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
