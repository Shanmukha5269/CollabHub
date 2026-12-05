package com.collabHub.auth.service;

import com.collabHub.auth.dto.LoginRequestDTO;
import com.collabHub.auth.security.JwtTokenProvider;
import com.collabHub.common.exception.UserNotFoundException;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    void bannedUserCannotLoginEvenWithCorrectPassword() {
        assertAccountCannotLogin(User.builder()
                .email("banned@example.com")
                .password("encoded")
                .status(UserStatus.BANNED)
                .build());
    }

    @Test
    void softDeletedUserCannotLoginEvenWithCorrectPassword() {
        assertAccountCannotLogin(User.builder()
                .email("deleted@example.com")
                .password("encoded")
                .status(UserStatus.ACTIVE)
                .deletedAt(LocalDateTime.now())
                .build());
    }

    @Test
    void refreshTokenIssuesAnAccessTokenForAnActiveUser() {
        User user = User.builder().email("active@example.com").password("encoded")
                .status(UserStatus.ACTIVE).build();
        when(jwtTokenProvider.validateRefreshToken("refresh")).thenReturn(true);
        when(jwtTokenProvider.getEmailFromToken("refresh")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwtTokenProvider.generateTokenFromEmail(user.getEmail())).thenReturn("access");

        assertEquals("access", authService.refreshAccessToken("refresh"));
    }

    @Test
    void accessTokenCannotBeUsedToRefresh() {
        when(jwtTokenProvider.validateRefreshToken("access")).thenReturn(false);

        assertThrows(UserNotFoundException.class, () -> authService.refreshAccessToken("access"));

        verify(userRepository, never()).findByEmail("active@example.com");
    }

    @Test
    void bannedUserCannotRefreshTokens() {
        User user = User.builder().email("banned@example.com").password("encoded")
                .status(UserStatus.BANNED).build();
        when(jwtTokenProvider.validateRefreshToken("refresh")).thenReturn(true);
        when(jwtTokenProvider.getEmailFromToken("refresh")).thenReturn(user.getEmail());
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThrows(UserNotFoundException.class, () -> authService.refreshAccessToken("refresh"));

        verify(jwtTokenProvider, never()).generateTokenFromEmail(user.getEmail());
    }

    private void assertAccountCannotLogin(User user) {
        LoginRequestDTO request = LoginRequestDTO.builder()
                .email(user.getEmail())
                .password("password")
                .build();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThrows(UserNotFoundException.class, () -> authService.login(request));

        verify(passwordEncoder, never()).matches(request.getPassword(), user.getPassword());
        verify(jwtTokenProvider, never()).generateTokenFromEmail(user.getEmail());
    }
}
