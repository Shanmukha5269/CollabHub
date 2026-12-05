package com.collabHub.admin.service;

import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapTest {

    private static final String BOOTSTRAP_PASSWORD = "CorrectHorseBattery!42";

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ApplicationArguments applicationArguments;

    @Test
    void disabledBootstrapDoesNotAccessTheDatabase() throws Exception {
        bootstrap(false, "", "", "").run(applicationArguments);

        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void createsInitialAdminWithAnEncodedPassword() throws Exception {
        when(userRepository.countByRoleAndStatusAndDeletedAtIsNull(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(0L);
        when(userRepository.findByEmail("admin@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(BOOTSTRAP_PASSWORD)).thenReturn("encoded-password");

        bootstrap(true, "Initial Admin", "admin@example.com", BOOTSTRAP_PASSWORD).run(applicationArguments);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User created = userCaptor.getValue();
        assertEquals(Role.ADMIN, created.getRole());
        assertEquals(UserStatus.ACTIVE, created.getStatus());
        assertEquals("encoded-password", created.getPassword());
    }

    @Test
    void promotesAnExistingAccountOnlyWhenBootstrapPasswordMatches() throws Exception {
        User existing = User.builder().id(10L).name("Initial Admin").email("admin@example.com")
                .password("existing-hash").role(Role.USER).status(UserStatus.ACTIVE).build();
        when(userRepository.countByRoleAndStatusAndDeletedAtIsNull(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(0L);
        when(userRepository.findByEmail(existing.getEmail())).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches(BOOTSTRAP_PASSWORD, "existing-hash")).thenReturn(true);

        bootstrap(true, "Initial Admin", existing.getEmail(), BOOTSTRAP_PASSWORD).run(applicationArguments);

        verify(userRepository).save(existing);
        assertEquals(Role.ADMIN, existing.getRole());
    }

    @Test
    void doesNotChangeAnExistingAdminOrRequireBootstrapCredentials() throws Exception {
        when(userRepository.countByRoleAndStatusAndDeletedAtIsNull(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(1L);

        bootstrap(true, "", "", "").run(applicationArguments);

        verify(userRepository, never()).findByEmail(any(String.class));
        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void rejectsMismatchedPasswordForAnExistingAccount() {
        User existing = User.builder().id(10L).email("admin@example.com")
                .password("existing-hash").role(Role.USER).status(UserStatus.ACTIVE).build();
        when(userRepository.countByRoleAndStatusAndDeletedAtIsNull(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(0L);
        when(userRepository.findByEmail(existing.getEmail())).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches(BOOTSTRAP_PASSWORD, "existing-hash")).thenReturn(false);

        assertThrows(IllegalStateException.class,
                () -> bootstrap(true, "Initial Admin", existing.getEmail(), BOOTSTRAP_PASSWORD)
                        .run(applicationArguments));

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void requiresAllConfigurationWhenBootstrapIsEnabledAndNoAdminExists() {
        when(userRepository.countByRoleAndStatusAndDeletedAtIsNull(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(0L);

        assertThrows(IllegalStateException.class,
                () -> bootstrap(true, "", "admin@example.com", BOOTSTRAP_PASSWORD).run(applicationArguments));

        verify(userRepository, never()).findByEmail(any(String.class));
    }

    @Test
    void requiresStrongBootstrapPassword() {
        when(userRepository.countByRoleAndStatusAndDeletedAtIsNull(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(0L);

        assertThrows(IllegalStateException.class,
                () -> bootstrap(true, "Initial Admin", "admin@example.com", "short")
                        .run(applicationArguments));

        verify(userRepository, never()).findByEmail(any(String.class));
    }

    private AdminBootstrap bootstrap(boolean enabled, String name, String email, String password) {
        return new AdminBootstrap(userRepository, passwordEncoder, enabled, name, email, password);
    }
}
