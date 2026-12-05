package com.collabHub.auth.controller;

import com.collabHub.auth.dto.AccessTokenResponseDTO;
import com.collabHub.auth.dto.AuthResponseDTO;
import com.collabHub.auth.dto.RefreshTokenRequestDTO;
import com.collabHub.auth.service.AuthService;
import com.collabHub.common.exception.UserNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @InjectMocks
    private AuthController authController;

    @Test
    void refreshReturnsNewAccessTokenInAuthResponse() {
        when(authService.refreshAccessToken("refresh")).thenReturn("access");

        ResponseEntity<AuthResponseDTO> response = authController.refresh(
                RefreshTokenRequestDTO.builder().refreshToken("refresh").build());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().isSuccess());
        assertInstanceOf(AccessTokenResponseDTO.class, response.getBody().getData());
        assertEquals("access", ((AccessTokenResponseDTO) response.getBody().getData()).getToken());
    }

    @Test
    void refreshReturnsGenericUnauthorizedResponseForInvalidToken() {
        when(authService.refreshAccessToken("bad-token"))
                .thenThrow(new UserNotFoundException("Invalid refresh token"));

        ResponseEntity<AuthResponseDTO> response = authController.refresh(
                RefreshTokenRequestDTO.builder().refreshToken("bad-token").build());

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertFalse(response.getBody().isSuccess());
        assertEquals("Invalid or expired refresh token", response.getBody().getMessage());
    }
}
