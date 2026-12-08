package com.smartshop.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

/**
 * Issues and validates HS256 JWT access tokens.
 * Rejects application startup if JWT_SECRET is missing or shorter than 32 bytes.
 */
@Service
public class JwtService {

    public static final String CLAIM_TOKEN_VERSION = "tokenVersion";
    private static final String OAUTH_STATE_SUBJECT = "google-oauth-state";
    private static final String OAUTH_STATE_PURPOSE = "GOOGLE_OAUTH_STATE";
    private static final int MIN_HS256_SECRET_BYTES = 32;

    private final JwtProperties jwtProperties;
    private SecretKey signingKey;

    public JwtService(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
    }

    @PostConstruct
    public void init() {
        String secret = jwtProperties.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET must be configured and non-blank");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_HS256_SECRET_BYTES) {
            throw new IllegalStateException(
                "JWT_SECRET must be at least " + MIN_HS256_SECRET_BYTES + " bytes for HS256"
            );
        }
        if (jwtProperties.getExpirationMs() <= 0) {
            throw new IllegalStateException("app.jwt.expiration-ms must be positive");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(Long userId, String email, List<String> roles) {
        return generateToken(userId, email, roles, 0);
    }

    public String generateToken(Long userId, String email, List<String> roles, int tokenVersion) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtProperties.getExpirationMs());

        return Jwts.builder()
            .subject(String.valueOf(userId))
            .claim("email", email)
            .claim("roles", roles)
            .claim(CLAIM_TOKEN_VERSION, tokenVersion)
            .issuedAt(now)
            .expiration(expiry)
            .signWith(signingKey, Jwts.SIG.HS256)
            .compact();
    }

    public Claims parseAndValidateClaims(String token) {
        Claims claims = Jwts.parser()
            .verifyWith(signingKey)
            .build()
            .parseSignedClaims(token)
            .getPayload();

        String subject = claims.getSubject();
        String email = claims.get("email", String.class);
        if (subject == null || subject.isBlank() || email == null || email.isBlank()) {
            throw new JwtException("Missing required JWT claims");
        }
        try {
            Long.parseLong(subject);
        } catch (NumberFormatException ex) {
            throw new JwtException("Invalid subject claim");
        }
        Object rawVersion = claims.get(CLAIM_TOKEN_VERSION);
        if (!(rawVersion instanceof Number versionNumber) || versionNumber.intValue() < 0) {
            throw new JwtException("Missing or invalid tokenVersion claim");
        }
        return claims;
    }

    public Long extractUserId(Claims claims) {
        return Long.parseLong(claims.getSubject());
    }

    public int extractTokenVersion(Claims claims) {
        Object rawVersion = claims.get(CLAIM_TOKEN_VERSION);
        if (!(rawVersion instanceof Number versionNumber)) {
            throw new JwtException("Missing or invalid tokenVersion claim");
        }
        return versionNumber.intValue();
    }

    public long getExpirationMs() {
        return jwtProperties.getExpirationMs();
    }

    public String generateOAuthStateToken(String nonce, long ttlMs) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + ttlMs);

        return Jwts.builder()
            .subject(OAUTH_STATE_SUBJECT)
            .claim("purpose", OAUTH_STATE_PURPOSE)
            .claim("nonce", nonce)
            .issuedAt(now)
            .expiration(expiry)
            .signWith(signingKey, Jwts.SIG.HS256)
            .compact();
    }

    public String parseAndValidateOAuthStateNonce(String stateToken) {
        Claims claims = Jwts.parser()
            .verifyWith(signingKey)
            .build()
            .parseSignedClaims(stateToken)
            .getPayload();

        String subject = claims.getSubject();
        String purpose = claims.get("purpose", String.class);
        String nonce = claims.get("nonce", String.class);
        if (!OAUTH_STATE_SUBJECT.equals(subject)
            || !OAUTH_STATE_PURPOSE.equals(purpose)
            || nonce == null
            || nonce.isBlank()) {
            throw new JwtException("Invalid OAuth state token");
        }
        return nonce;
    }
}
