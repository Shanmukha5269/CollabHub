package com.collabHub.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;


@Slf4j
@Component
public class JwtTokenProvider {

    private static final String TOKEN_TYPE_CLAIM = "token_type";
    private static final String ACCESS_TOKEN = "access";
    private static final String REFRESH_TOKEN = "refresh";

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration}")  // 24 hours in milliseconds
    private long jwtExpirationMs;

    @Value("${app.jwt.refresh-expiration}")  // 7 days in milliseconds
    private long refreshTokenExpirationMs;

    // Generate JWT token for username

    public String generateToken(Authentication authentication) {
        return generateToken(authentication.getName());
    }


    // Generate JWT token from email (for login endpoint)

    public String generateTokenFromEmail(String email) {
        return generateToken(email);
    }

     // Generate refresh token

    public String generateRefreshToken(String email) {
        return buildToken(email, refreshTokenExpirationMs, REFRESH_TOKEN);
    }

    private String generateToken(String email) {
        return buildToken(email, jwtExpirationMs, ACCESS_TOKEN);
    }

    private String buildToken(String email, long expirationMs, String tokenType) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .setSubject(email)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .claim(TOKEN_TYPE_CLAIM, tokenType)
                .signWith(getSigningKey(), SignatureAlgorithm.HS512)
                .compact();
    }

    public String getEmailFromToken(String token) {
        Claims claims = getAllClaimsFromToken(token);
        return claims.getSubject();
    }

    public boolean validateToken(String token) {
        return validateTokenType(token, ACCESS_TOKEN);
    }

    public boolean validateRefreshToken(String token) {
        return validateTokenType(token, REFRESH_TOKEN);
    }

    private boolean validateTokenType(String token, String expectedType) {
        try {
            Claims claims = getAllClaimsFromToken(token);
            return expectedType.equals(claims.get(TOKEN_TYPE_CLAIM, String.class));
        } catch (Exception ex) {
            log.debug("Token validation failed: {}", ex.getMessage());
            return false;
        }
    }

    private Claims getAllClaimsFromToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = jwtSecret.getBytes();
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public boolean isTokenExpired(String token) {
        try {
            Claims claims = getAllClaimsFromToken(token);
            return claims.getExpiration().before(new Date());
        } catch (Exception ex) {
            log.error("Error checking token expiration: {}", ex.getMessage());
            return true;
        }
    }
}
