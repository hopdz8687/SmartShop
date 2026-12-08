package com.smartshop.modules.auth.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.auth.config.GoogleOAuthProperties;
import com.smartshop.modules.auth.dto.GoogleUserInfo;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.Locator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigInteger;
import java.security.Key;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

@Component
public class DefaultGoogleOAuthClient implements GoogleOAuthClient {

    static final String GOOGLE_TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    static final String GOOGLE_CERTS_ENDPOINT = "https://www.googleapis.com/oauth2/v3/certs";
    private static final String EXPECTED_JWS_ALGORITHM = "RS256";
    private static final Set<String> VALID_ISSUERS = Set.of("https://accounts.google.com", "accounts.google.com");
    private static final Duration CERTS_CACHE_TTL = Duration.ofHours(1);

    private final GoogleOAuthProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String tokenEndpoint;
    private final String certsEndpoint;

    private volatile Map<String, PublicKey> cachedKeys = Map.of();
    private volatile Instant certsFetchedAt = Instant.EPOCH;

    @Autowired
    public DefaultGoogleOAuthClient(GoogleOAuthProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, RestClient.create(), GOOGLE_TOKEN_ENDPOINT, GOOGLE_CERTS_ENDPOINT);
    }

    DefaultGoogleOAuthClient(
        GoogleOAuthProperties properties,
        ObjectMapper objectMapper,
        RestClient restClient,
        String tokenEndpoint,
        String certsEndpoint
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
        this.tokenEndpoint = tokenEndpoint;
        this.certsEndpoint = certsEndpoint;
    }

    @Override
    public GoogleUserInfo exchangeCodeAndVerifyIdToken(String code, String expectedNonce) {
        String idToken = exchangeAuthorizationCode(code);
        return verifyIdToken(idToken, expectedNonce);
    }

    private String exchangeAuthorizationCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("redirect_uri", properties.getRedirectUri());
        form.add("grant_type", "authorization_code");

        try {
            String rawBody = restClient.post()
                .uri(tokenEndpoint)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);

            if (rawBody == null || rawBody.isBlank()) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_AUTH_FAILED",
                    "Empty response from Google token endpoint"
                );
            }

            JsonNode root = objectMapper.readTree(rawBody);
            String idToken = root.path("id_token").asText("");
            if (idToken.isBlank()) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_AUTH_FAILED",
                    "Google did not return an ID token"
                );
            }
            return idToken;
        } catch (BusinessException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new BusinessException(
                HttpStatus.UNAUTHORIZED,
                "GOOGLE_AUTH_FAILED",
                "Failed to exchange Google authorization code"
            );
        } catch (Exception ex) {
            throw new BusinessException(
                HttpStatus.UNAUTHORIZED,
                "GOOGLE_AUTH_FAILED",
                "Failed to process Google token response"
            );
        }
    }

    private GoogleUserInfo verifyIdToken(String idToken, String expectedNonce) {
        try {
            Locator<Key> keyLocator = header -> {
                if (!(header instanceof JwsHeader jwsHeader)) {
                    throw new JwtException("Unsupported JWT header");
                }
                if (!EXPECTED_JWS_ALGORITHM.equals(jwsHeader.getAlgorithm())) {
                    throw new JwtException("Unsupported Google ID token signing algorithm");
                }
                String kid = jwsHeader.getKeyId();
                if (kid == null || kid.isBlank()) {
                    throw new JwtException("Missing kid in Google ID token");
                }
                return resolveGooglePublicKey(kid);
            };

            Claims claims = Jwts.parser()
                .keyLocator(keyLocator)
                .build()
                .parseSignedClaims(idToken)
                .getPayload();

            Date expiration = claims.getExpiration();
            if (expiration == null || !expiration.after(new Date())) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_TOKEN_INVALID",
                    "Google ID token is expired"
                );
            }

            String issuer = claims.getIssuer();
            if (issuer == null || !VALID_ISSUERS.contains(issuer)) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_TOKEN_INVALID",
                    "Invalid Google token issuer"
                );
            }

            Set<String> audience = claims.getAudience();
            if (audience == null || !audience.contains(properties.getClientId())) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_TOKEN_INVALID",
                    "Invalid Google token audience"
                );
            }

            String azp = claims.get("azp", String.class);
            if (audience.size() > 1) {
                if (azp == null || !properties.getClientId().equals(azp)) {
                    throw new BusinessException(
                        HttpStatus.UNAUTHORIZED,
                        "GOOGLE_TOKEN_INVALID",
                        "Invalid Google token authorized party"
                    );
                }
            } else if (azp != null && !azp.isBlank() && !properties.getClientId().equals(azp)) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_TOKEN_INVALID",
                    "Invalid Google token authorized party"
                );
            }

            String nonce = claims.get("nonce", String.class);
            if (expectedNonce == null || !expectedNonce.equals(nonce)) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_TOKEN_INVALID",
                    "Invalid Google token nonce"
                );
            }

            String sub = claims.getSubject();
            String email = claims.get("email", String.class);
            if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
                throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "GOOGLE_TOKEN_INVALID",
                    "Google token is missing required identity claims"
                );
            }

            Object rawVerified = claims.get("email_verified");
            boolean emailVerified = rawVerified instanceof Boolean b
                ? b
                : "true".equalsIgnoreCase(String.valueOf(rawVerified));

            String name = claims.get("name", String.class);
            String picture = claims.get("picture", String.class);

            return new GoogleUserInfo(sub, email, emailVerified, name, picture);
        } catch (BusinessException ex) {
            throw ex;
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BusinessException(
                HttpStatus.UNAUTHORIZED,
                "GOOGLE_TOKEN_INVALID",
                "Invalid or expired Google ID token"
            );
        }
    }

    private PublicKey resolveGooglePublicKey(String kid) {
        Instant now = Instant.now();
        Map<String, PublicKey> keys = cachedKeys;
        if (keys.isEmpty() || certsFetchedAt.plus(CERTS_CACHE_TTL).isBefore(now) || !keys.containsKey(kid)) {
            keys = fetchGoogleCerts();
        }
        PublicKey key = keys.get(kid);
        if (key == null) {
            throw new JwtException("Unknown Google signing key");
        }
        return key;
    }

    private synchronized Map<String, PublicKey> fetchGoogleCerts() {
        try {
            String rawJson = restClient.get()
                .uri(certsEndpoint)
                .retrieve()
                .body(String.class);

            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode keysNode = root.path("keys");
            Map<String, PublicKey> parsed = new HashMap<>();
            if (keysNode.isArray()) {
                KeyFactory keyFactory = KeyFactory.getInstance("RSA");
                Base64.Decoder urlDecoder = Base64.getUrlDecoder();
                for (JsonNode item : keysNode) {
                    if (!"RSA".equals(item.path("kty").asText(""))) {
                        continue;
                    }
                    String kid = item.path("kid").asText("");
                    String n = item.path("n").asText("");
                    String e = item.path("e").asText("");
                    if (kid.isBlank() || n.isBlank() || e.isBlank()) {
                        continue;
                    }
                    BigInteger modulus = new BigInteger(1, urlDecoder.decode(n));
                    BigInteger exponent = new BigInteger(1, urlDecoder.decode(e));
                    PublicKey publicKey = keyFactory.generatePublic(new RSAPublicKeySpec(modulus, exponent));
                    parsed.put(kid, publicKey);
                }
            }
            if (!parsed.isEmpty()) {
                this.cachedKeys = Map.copyOf(parsed);
                this.certsFetchedAt = Instant.now();
            }
            return this.cachedKeys;
        } catch (Exception ex) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "GOOGLE_AUTH_UNAVAILABLE",
                "Unable to verify Google signing keys"
            );
        }
    }
}
