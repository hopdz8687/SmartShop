package com.smartshop.modules.auth.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.auth.config.GoogleOAuthProperties;
import com.smartshop.modules.auth.dto.GoogleUserInfo;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DefaultGoogleOAuthClientTest {

    private static final String CLIENT_ID = "test-client-id.apps.googleusercontent.com";
    private static final String CLIENT_SECRET = "super-secret-do-not-leak";
    private static final String KID = "test-kid-1";

    private static KeyPair validKeyPair;
    private static KeyPair rogueKeyPair;
    private static String jwksJson;

    private ObjectMapper objectMapper;
    private GoogleOAuthProperties properties;
    private MockRestServiceServer mockServer;
    private DefaultGoogleOAuthClient client;

    @BeforeAll
    static void initKeys() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        validKeyPair = gen.generateKeyPair();
        rogueKeyPair = gen.generateKeyPair();

        RSAPublicKey rsaPub = (RSAPublicKey) validKeyPair.getPublic();
        String n = Base64.getUrlEncoder().withoutPadding().encodeToString(toUnsignedBytes(rsaPub.getModulus()));
        String e = Base64.getUrlEncoder().withoutPadding().encodeToString(toUnsignedBytes(rsaPub.getPublicExponent()));
        jwksJson = """
            {"keys":[{"kty":"RSA","alg":"RS256","use":"sig","kid":"%s","n":"%s","e":"%s"}]}
            """.formatted(KID, n, e);
    }

    private static byte[] toUnsignedBytes(BigInteger value) {
        byte[] raw = value.toByteArray();
        if (raw.length > 1 && raw[0] == 0) {
            byte[] trimmed = new byte[raw.length - 1];
            System.arraycopy(raw, 1, trimmed, 0, trimmed.length);
            return trimmed;
        }
        return raw;
    }

    @BeforeEach
    void setUp() {
        this.objectMapper = new ObjectMapper();
        this.properties = new GoogleOAuthProperties();
        this.properties.setEnabled(true);
        this.properties.setClientId(CLIENT_ID);
        this.properties.setClientSecret(CLIENT_SECRET);
        this.properties.setRedirectUri("http://localhost:5173/auth/google/callback");

        RestClient.Builder builder = RestClient.builder();
        this.mockServer = MockRestServiceServer.bindTo(builder).build();
        this.client = new DefaultGoogleOAuthClient(
            properties,
            objectMapper,
            builder.build(),
            DefaultGoogleOAuthClient.GOOGLE_TOKEN_ENDPOINT,
            DefaultGoogleOAuthClient.GOOGLE_CERTS_ENDPOINT
        );
    }

    private void stubTokenAndCerts(String idToken, boolean stubCerts) {
        mockServer.expect(requestTo(DefaultGoogleOAuthClient.GOOGLE_TOKEN_ENDPOINT))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withSuccess("{\"id_token\":\"" + idToken + "\"}", MediaType.APPLICATION_JSON));
        if (stubCerts) {
            mockServer.expect(requestTo(DefaultGoogleOAuthClient.GOOGLE_CERTS_ENDPOINT))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(jwksJson, MediaType.APPLICATION_JSON));
        }
    }

    private String buildIdToken(
        KeyPair keyPair,
        String kid,
        String issuer,
        Object audience,
        String azp,
        Date expiration,
        String nonce,
        String subject,
        String email,
        Boolean emailVerified
    ) {
        var builder = Jwts.builder()
            .header().keyId(kid).and()
            .issuedAt(new Date())
            .expiration(expiration);
        if (issuer != null) builder.issuer(issuer);
        if (subject != null) builder.subject(subject);
        if (audience instanceof String s) builder.audience().add(s).and();
        if (audience instanceof List<?> list) {
            var aud = builder.audience();
            for (Object item : list) aud.add(String.valueOf(item));
            aud.and();
        }
        if (azp != null) builder.claim("azp", azp);
        if (nonce != null) builder.claim("nonce", nonce);
        if (email != null) builder.claim("email", email);
        if (emailVerified != null) builder.claim("email_verified", emailVerified);
        builder.claim("name", "Google Tester");
        return builder.signWith(keyPair.getPrivate(), Jwts.SIG.RS256).compact();
    }

    @Test
    void validRs256TokenWithMatchingClaimsSucceeds_includingMultiAudienceWithAzp() {
        Date exp = new Date(System.currentTimeMillis() + 60_000);
        String idToken = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            List.of(CLIENT_ID, "other-client"), CLIENT_ID,
            exp, "nonce-123", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(idToken, true);

        GoogleUserInfo userInfo = client.exchangeCodeAndVerifyIdToken("code-1", "nonce-123");
        assertThat(userInfo.sub()).isEqualTo("sub-1");
        assertThat(userInfo.email()).isEqualTo("alice@gmail.com");
        assertThat(userInfo.emailVerified()).isTrue();
        mockServer.verify();
    }

    @Test
    void forgedSignatureIsRejectedWithoutLeakingSecrets() {
        Date exp = new Date(System.currentTimeMillis() + 60_000);
        String forged = buildIdToken(
            rogueKeyPair, KID, "https://accounts.google.com",
            CLIENT_ID, null, exp, "nonce-123", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(forged, true);

        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-1", "nonce-123"))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> {
                BusinessException be = (BusinessException) ex;
                assertThat(be.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                assertThat(be.getErrorCode()).isEqualTo("GOOGLE_TOKEN_INVALID");
                assertThat(be.getMessage()).doesNotContain(CLIENT_SECRET).doesNotContain(forged);
            });
    }

    @Test
    void nonRs256AlgorithmIsRejected() {
        Date exp = new Date(System.currentTimeMillis() + 60_000);
        String hsToken = Jwts.builder()
            .header().keyId(KID).and()
            .issuer("https://accounts.google.com")
            .subject("sub-1")
            .audience().add(CLIENT_ID).and()
            .expiration(exp)
            .claim("nonce", "nonce-123")
            .claim("email", "alice@gmail.com")
            .claim("email_verified", true)
            .signWith(Keys.hmacShaKeyFor("01234567890123456789012345678901".getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
            .compact();
        stubTokenAndCerts(hsToken, false);

        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-1", "nonce-123"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");
    }

    @Test
    void wrongIssuerAudienceOrAzpIsRejected() {
        Date exp = new Date(System.currentTimeMillis() + 60_000);

        // Wrong issuer
        String badIss = buildIdToken(
            validKeyPair, KID, "https://evil.example.com",
            CLIENT_ID, null, exp, "nonce-1", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(badIss, true);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-1", "nonce-1"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");

        mockServer.reset();
        String badAud = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            "other-client-id", null, exp, "nonce-2", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(badAud, false);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-2", "nonce-2"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");

        mockServer.reset();
        String badAzp = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            List.of(CLIENT_ID, "other-client"), "wrong-azp", exp, "nonce-3", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(badAzp, false);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-3", "nonce-3"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");
    }

    @Test
    void expiredTokenWrongNonceAndMissingSubOrEmailAreRejected() {
        Date past = new Date(System.currentTimeMillis() - 60_000);
        Date future = new Date(System.currentTimeMillis() + 60_000);

        String expired = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            CLIENT_ID, null, past, "nonce-1", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(expired, true);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-1", "nonce-1"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");

        mockServer.reset();
        String wrongNonce = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            CLIENT_ID, null, future, "other-nonce", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(wrongNonce, false);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-2", "expected-nonce"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");

        mockServer.reset();
        String missingSub = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            CLIENT_ID, null, future, "nonce-3", null, "alice@gmail.com", true
        );
        stubTokenAndCerts(missingSub, false);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-3", "nonce-3"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");

        mockServer.reset();
        String missingEmail = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            CLIENT_ID, null, future, "nonce-4", "sub-1", null, true
        );
        stubTokenAndCerts(missingEmail, false);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-4", "nonce-4"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");
    }

    @Test
    void unverifiedEmailFlagIsPreservedAndUnknownKidOrUnavailableJwksFailsSafely() {
        Date future = new Date(System.currentTimeMillis() + 60_000);

        String unverified = buildIdToken(
            validKeyPair, KID, "https://accounts.google.com",
            CLIENT_ID, null, future, "nonce-1", "sub-1", "alice@gmail.com", false
        );
        stubTokenAndCerts(unverified, true);
        GoogleUserInfo info = client.exchangeCodeAndVerifyIdToken("code-1", "nonce-1");
        assertThat(info.emailVerified()).isFalse();

        mockServer.reset();
        String unknownKid = buildIdToken(
            validKeyPair, "unknown-kid", "https://accounts.google.com",
            CLIENT_ID, null, future, "nonce-2", "sub-1", "alice@gmail.com", true
        );
        stubTokenAndCerts(unknownKid, true);
        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-2", "nonce-2"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("GOOGLE_TOKEN_INVALID");

        mockServer.reset();
        String validToken = buildIdToken(
            validKeyPair, "force-refresh-kid", "https://accounts.google.com",
            CLIENT_ID, null, future, "nonce-3", "sub-1", "alice@gmail.com", true
        );
        mockServer.expect(requestTo(DefaultGoogleOAuthClient.GOOGLE_TOKEN_ENDPOINT))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withSuccess("{\"id_token\":\"" + validToken + "\"}", MediaType.APPLICATION_JSON));
        mockServer.expect(requestTo(DefaultGoogleOAuthClient.GOOGLE_CERTS_ENDPOINT))
            .andExpect(method(HttpMethod.GET))
            .andRespond(withServerError());

        assertThatThrownBy(() -> client.exchangeCodeAndVerifyIdToken("code-3", "nonce-3"))
            .isInstanceOf(BusinessException.class)
            .satisfies(ex -> {
                BusinessException be = (BusinessException) ex;
                assertThat(be.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                assertThat(be.getErrorCode()).isEqualTo("GOOGLE_AUTH_UNAVAILABLE");
            });
    }
}
