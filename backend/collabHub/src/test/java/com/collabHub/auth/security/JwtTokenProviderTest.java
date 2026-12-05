package com.collabHub.auth.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(jwtTokenProvider, "jwtSecret", "a".repeat(64));
        ReflectionTestUtils.setField(jwtTokenProvider, "jwtExpirationMs", 60_000L);
        ReflectionTestUtils.setField(jwtTokenProvider, "refreshTokenExpirationMs", 604_800_000L);
    }

    @Test
    void accessAndRefreshTokensAreValidOnlyForTheirIntendedPurpose() {
        String email = "user@example.com";
        String accessToken = jwtTokenProvider.generateTokenFromEmail(email);
        String refreshToken = jwtTokenProvider.generateRefreshToken(email);

        assertTrue(jwtTokenProvider.validateToken(accessToken));
        assertFalse(jwtTokenProvider.validateToken(refreshToken));
        assertTrue(jwtTokenProvider.validateRefreshToken(refreshToken));
        assertFalse(jwtTokenProvider.validateRefreshToken(accessToken));
        assertEquals(email, jwtTokenProvider.getEmailFromToken(refreshToken));
    }
}
