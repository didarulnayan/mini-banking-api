package com.minibank.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.minibank.audit.AuditService;
import com.minibank.security.AuthenticatedUser;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final AuthenticatedUser ADMIN = new AuthenticatedUser(1L, Role.ADMIN);

    @Mock UserRepository userRepository;
    @Mock AuditService auditService;
    @InjectMocks UserService service;

    @Test
    void adminCanDisableAndReEnableACustomer() {
        User customer = new User("Rahim", "rahim@example.com", "hash", Role.CUSTOMER);
        when(userRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(customer));

        assertThat(service.disableUser(ADMIN, 8L, "Fraud").status()).isEqualTo(UserStatus.DISABLED);
        assertThatThrownBy(() -> service.disableUser(ADMIN, 8L, "Again"))
                .extracting("code").isEqualTo("USER_ALREADY_DISABLED");
        assertThat(service.enableUser(ADMIN, 8L, "Cleared").status()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void adminCannotDisableThemselves() {
        assertThatThrownBy(() -> service.disableUser(ADMIN, 1L, "oops"))
                .extracting("code").isEqualTo("CANNOT_DISABLE_SELF");
        verify(userRepository, never()).findByIdForUpdate(anyLong());
    }
}
