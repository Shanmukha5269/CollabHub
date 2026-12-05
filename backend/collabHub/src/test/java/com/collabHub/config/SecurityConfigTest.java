package com.collabHub.config;

import com.collabHub.auth.security.JwtAuthenticationFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class SecurityConfigTest {

    @Test
    void corsUsesTheConfiguredCommaSeparatedOriginList() {
        SecurityConfig securityConfig = new SecurityConfig(mock(JwtAuthenticationFilter.class));
        ReflectionTestUtils.setField(
                securityConfig, "corsAllowedOrigins", "https://app.example.com, https://admin.example.com");

        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        CorsConfiguration configuration =
                source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/users"));

        assertNotNull(configuration);
        assertEquals(
                List.of("https://app.example.com", "https://admin.example.com"),
                configuration.getAllowedOrigins());
        assertTrue(configuration.getAllowCredentials());
    }
}
