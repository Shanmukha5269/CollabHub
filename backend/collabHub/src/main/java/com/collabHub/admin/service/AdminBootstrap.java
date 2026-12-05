package com.collabHub.admin.service;

import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Component
@Slf4j
public class AdminBootstrap implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;
    private final String name;
    private final String email;
    private final String password;

    public AdminBootstrap(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.bootstrap.enabled:false}") boolean enabled,
            @Value("${app.admin.bootstrap.name:}") String name,
            @Value("${app.admin.bootstrap.email:}") String email,
            @Value("${app.admin.bootstrap.password:}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
        this.name = name;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }

        long activeAdminCount = userRepository.countByRoleAndStatusAndDeletedAtIsNull(
                Role.ADMIN, UserStatus.ACTIVE);
        if (activeAdminCount > 0) {
            log.info("Administrator bootstrap skipped because an active administrator already exists");
            return;
        }

        validateConfiguration();

        String normalizedEmail = email.trim();
        User bootstrapUser = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (bootstrapUser != null) {
            if (bootstrapUser.getDeletedAt() != null) {
                throw new IllegalStateException("Bootstrap email belongs to a deleted account");
            }
            if (!passwordEncoder.matches(password, bootstrapUser.getPassword())) {
                throw new IllegalStateException(
                        "Bootstrap password does not match the existing account password");
            }
            bootstrapUser.setRole(Role.ADMIN);
            bootstrapUser.setStatus(UserStatus.ACTIVE);
            userRepository.save(bootstrapUser);
            log.info("Existing account promoted to the initial administrator");
            return;
        }

        User administrator = User.builder()
                .name(name.trim())
                .email(normalizedEmail)
                .password(passwordEncoder.encode(password))
                .role(Role.ADMIN)
                .status(UserStatus.ACTIVE)
                .build();
        userRepository.save(administrator);
        log.info("Initial administrator account created");
    }

    private void validateConfiguration() {
        if (!StringUtils.hasText(name) || !StringUtils.hasText(email) || !StringUtils.hasText(password)) {
            throw new IllegalStateException(
                    "Admin bootstrap is enabled, but name, email, and password must all be configured");
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(
                    "Admin bootstrap password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
    }
}
