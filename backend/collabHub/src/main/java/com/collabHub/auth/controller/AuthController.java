package com.collabHub.auth.controller;

import com.collabHub.auth.dto.AuthResponseDTO;
import com.collabHub.auth.dto.AccessTokenResponseDTO;
import com.collabHub.auth.dto.LoginRequestDTO;
import com.collabHub.auth.dto.LoginResponseDTO;
import com.collabHub.auth.dto.RefreshTokenRequestDTO;
import com.collabHub.auth.service.AuthService;
import com.collabHub.common.exception.UserNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Auth Controller
 * Handles login and access-token refresh endpoints
 */
@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody LoginRequestDTO loginRequestDTO) {
        log.info("Login request received for email: {}", loginRequestDTO.getEmail());

        try {
            LoginResponseDTO response = authService.login(loginRequestDTO);
            
            AuthResponseDTO authResponse = AuthResponseDTO.builder()
                    .success(true)
                    .message("Login successful")
                    .data(response)
                    .status(HttpStatus.OK.value())
                    .build();

            log.info("Login successful for email: {}", loginRequestDTO.getEmail());
            return ResponseEntity.ok(authResponse);

        } catch (UserNotFoundException ex) {
            log.warn("Login rejected for email: {}", loginRequestDTO.getEmail());
            
            return unauthorized("Invalid email or password");
        }
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponseDTO> refresh(
            @Valid @RequestBody RefreshTokenRequestDTO refreshTokenRequestDTO) {
        try {
            String token = authService.refreshAccessToken(refreshTokenRequestDTO.getRefreshToken());
            AuthResponseDTO response = AuthResponseDTO.builder()
                    .success(true)
                    .message("Token refreshed successfully")
                    .data(AccessTokenResponseDTO.builder().token(token).build())
                    .status(HttpStatus.OK.value())
                    .build();
            return ResponseEntity.ok(response);
        } catch (UserNotFoundException ex) {
            log.warn("Token refresh rejected");
            return unauthorized("Invalid or expired refresh token");
        }
    }

    private ResponseEntity<AuthResponseDTO> unauthorized(String message) {
        AuthResponseDTO errorResponse = AuthResponseDTO.builder()
                .success(false)
                .message(message)
                .status(HttpStatus.UNAUTHORIZED.value())
                .build();
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(errorResponse);
    }
}
