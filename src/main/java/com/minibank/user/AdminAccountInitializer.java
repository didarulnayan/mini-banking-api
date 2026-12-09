package com.minibank.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first ADMIN when the application starts.
 *
 * <p>Nobody can register as an admin through the API, so the first one must come
 * from somewhere trusted: the server's own configuration (ADMIN_EMAIL and
 * ADMIN_PASSWORD environment variables). Nothing is hard-coded. If the variables are
 * missing, no admin is created. If the admin already exists, nothing changes.
 */
@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);
    private static final int MIN_ADMIN_PASSWORD_LENGTH = 12;

    private final AdminProperties adminProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminAccountInitializer(AdminProperties adminProperties,
                                   UserRepository userRepository,
                                   PasswordEncoder passwordEncoder) {
        this.adminProperties = adminProperties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!adminProperties.isConfigured()) {
            log.info("ADMIN_EMAIL/ADMIN_PASSWORD not set; skipping admin creation");
            return;
        }
        if (adminProperties.password().length() < MIN_ADMIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "ADMIN_PASSWORD must be at least " + MIN_ADMIN_PASSWORD_LENGTH + " characters");
        }

        String email = User.normalizeEmail(adminProperties.email());
        if (userRepository.existsByEmail(email)) {
            log.info("Admin account already exists; nothing to do");
            return;
        }

        String fullName = adminProperties.fullName() == null || adminProperties.fullName().isBlank()
                ? "System Administrator"
                : adminProperties.fullName();
        User admin = new User(fullName, email, passwordEncoder.encode(adminProperties.password()), Role.ADMIN);
        userRepository.save(admin);
        log.info("Created initial admin account userId={}", admin.getId());
    }
}
