package com.smartshop.modules.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.auth.config.PasswordResetProperties;
import com.smartshop.modules.auth.dto.ForgotPasswordRequest;
import com.smartshop.modules.auth.entity.PasswordResetToken;
import com.smartshop.modules.auth.repository.PasswordResetTokenRepository;
import com.smartshop.modules.auth.service.PasswordResetMailService;
import com.smartshop.modules.auth.service.PasswordResetService;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.security.JwtService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PasswordResetIntegrationTest {

    private static final String INITIAL_PASSWORD = "OldPassword123!";
    private static final Pattern TOKEN_PATTERN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordResetTokenRepository tokenRepository;

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private PasswordResetMailService passwordResetMailService;

    @Autowired
    private PasswordResetProperties passwordResetProperties;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private JavaMailSender mailSender;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private User activeUser;
    private User lockedUser;
    private User deletedUser;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        passwordResetService.clearIpRateLimits();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        activeUser = createUser("pr-active-" + suffix + "@smartshop.local", "Active User", UserStatus.ACTIVE, null);
        lockedUser = createUser("pr-locked-" + suffix + "@smartshop.local", "Locked User", UserStatus.LOCKED, null);
        deletedUser = createUser(
            "pr-deleted-" + suffix + "@smartshop.local",
            "Deleted User",
            UserStatus.INACTIVE,
            LocalDateTime.now().minusDays(1)
        );
    }

    @Test
    void forgotPasswordSendsHashedTokenEmailAndResetsPasswordAndInvalidatesOldJwt() throws Exception {
        String oldJwt = jwtService.generateToken(activeUser.getId(), activeUser.getEmail(), List.of("CUSTOMER"), 0);

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", activeUser.getEmail()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));

        String rawToken = captureSentToken();
        assertThat(rawToken).hasSize(43);

        String expectedHash = PasswordResetService.sha256Hex(rawToken);
        PasswordResetToken stored = tokenRepository.findByTokenHash(expectedHash).orElseThrow();
        assertThat(stored.getTokenHash()).isEqualTo(expectedHash);
        assertThat(stored.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(stored.getUsedAt()).isNull();

        // Verify endpoint succeeds
        mockMvc.perform(get("/api/v1/auth/reset-password/verify")
                .param("token", rawToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.valid").value(true));

        // Mismatch confirmPassword is rejected and does not consume token
        mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "token", rawToken,
                    "newPassword", "NewResetPass123!",
                    "confirmPassword", "DifferentPass123!"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("PASSWORD_CONFIRMATION_MISMATCH"));

        // Valid reset succeeds
        String newPassword = "NewResetPass123!";
        mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "token", rawToken,
                    "newPassword", newPassword,
                    "confirmPassword", newPassword
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));

        User updatedUser = userRepository.findById(activeUser.getId()).orElseThrow();
        assertThat(updatedUser.getTokenVersion()).isEqualTo(1);
        assertThat(passwordEncoder.matches(newPassword, updatedUser.getPasswordHash())).isTrue();

        PasswordResetToken usedToken = tokenRepository.findById(stored.getId()).orElseThrow();
        assertThat(usedToken.getUsedAt()).isNotNull();

        // Old JWT is rejected immediately
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + oldJwt))
            .andExpect(status().isUnauthorized());

        // Reusing the same token must fail
        mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "token", rawToken,
                    "newPassword", "AnotherPass123!",
                    "confirmPassword", "AnotherPass123!"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_RESET_TOKEN"));

        // Old password fails, new password works
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", activeUser.getEmail(),
                    "password", INITIAL_PASSWORD
                ))))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", activeUser.getEmail(),
                    "password", newPassword
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    @Test
    void nonExistentLockedAndDeletedUsersReturnNeutralResponseWithoutSendingEmail() throws Exception {
        for (String email : List.of(
            "missing-" + UUID.randomUUID() + "@smartshop.local",
            lockedUser.getEmail(),
            deletedUser.getEmail()
        )) {
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        }

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void expiredAndInvalidTokensAreRejected() throws Exception {
        String rawExpired = "expired-token-" + UUID.randomUUID();
        tokenRepository.saveAndFlush(PasswordResetToken.builder()
            .user(activeUser)
            .tokenHash(PasswordResetService.sha256Hex(rawExpired))
            .expiresAt(LocalDateTime.now().minusMinutes(1))
            .build());

        mockMvc.perform(get("/api/v1/auth/reset-password/verify")
                .param("token", rawExpired))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_RESET_TOKEN"));

        mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "token", rawExpired,
                    "newPassword", "ValidNewPass123!",
                    "confirmPassword", "ValidNewPass123!"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_RESET_TOKEN"));

        mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "token", "completely-invalid-token",
                    "newPassword", "ValidNewPass123!",
                    "confirmPassword", "ValidNewPass123!"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_RESET_TOKEN"));
    }

    @Test
    void issuingNewTokenInvalidatesPreviousUnusedTokenAndEnforcesCooldownAndHourlyLimit() throws Exception {
        // First request sends mail #1
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", activeUser.getEmail()))))
            .andExpect(status().isOk());

        String firstToken = captureSentToken();

        // Immediate second request hits 60s cooldown -> neutral 200, no second email
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", activeUser.getEmail()))))
            .andExpect(status().isOk());

        verify(mailSender, after(150).times(1)).send(any(MimeMessage.class));

        // Backdate first token beyond cooldown -> second request sends mail #2 and invalidates firstToken
        PasswordResetToken firstStored = tokenRepository.findByTokenHash(PasswordResetService.sha256Hex(firstToken))
            .orElseThrow();
        firstStored.setCreatedAt(LocalDateTime.now().minusMinutes(5));
        tokenRepository.saveAndFlush(firstStored);
        // Native update on created_at if updatable=false
        // Ensure created_at is backdated via JPQL/entity: createdAt is updatable=false, so let's insert 4 older tokens
        for (int i = 0; i < 4; i++) {
            tokenRepository.saveAndFlush(PasswordResetToken.builder()
                .user(activeUser)
                .tokenHash(PasswordResetService.sha256Hex("hist-" + i + "-" + UUID.randomUUID()))
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .usedAt(LocalDateTime.now().minusMinutes(10))
                .createdAt(LocalDateTime.now().minusMinutes(10 + i))
                .build());
        }

        // Now user has 5 tokens in the last hour -> next request hits hourly limit (no mail sent)
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", activeUser.getEmail()))))
            .andExpect(status().isOk());

        verify(mailSender, after(150).times(1)).send(any(MimeMessage.class));

        // Also verify issuing a new token via service after clearing old ones marks previous unused token as used
        User secondUser = createUser("pr-second-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Second User", UserStatus.ACTIVE, null);
        String oldRaw = "old-unused-" + UUID.randomUUID();
        PasswordResetToken oldUnused = tokenRepository.saveAndFlush(PasswordResetToken.builder()
            .user(secondUser)
            .tokenHash(PasswordResetService.sha256Hex(oldRaw))
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .createdAt(LocalDateTime.now().minusMinutes(5))
            .build());
        // Force created_at older than 60s via entity? @Column(updatable=false) only blocks UPDATE, not INSERT!
        // Here we passed createdAt on INSERT, so it persisted as now-5min.
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", secondUser.getEmail()))))
            .andExpect(status().isOk());

        assertThat(tokenRepository.findById(oldUnused.getId()).orElseThrow().getUsedAt()).isNotNull();
    }

    @Test
    void concurrentResetRequestsAllowOnlyOneSuccessAndRollBackOnMailFailure() throws Exception {
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", activeUser.getEmail()))))
            .andExpect(status().isOk());

        String rawToken = captureSentToken();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                final String pwd = "ConcurrentPass" + i + "123!";
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    MvcResult res = mockMvc.perform(post("/api/v1/auth/reset-password")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                "token", rawToken,
                                "newPassword", pwd,
                                "confirmPassword", pwd
                            ))))
                        .andReturn();
                    statuses.add(res.getResponse().getStatus());
                    return null;
                }));
            }
            ready.await();
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(statuses).containsExactlyInAnyOrder(200, 400);

        // Async non-blocking HTTP response + rollback safety + targeted failure invalidation
        User slowUser = createUser("pr-slow-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Slow User", UserStatus.ACTIVE, null);
        CountDownLatch smtpStarted = new CountDownLatch(1);
        CountDownLatch smtpGate = new CountDownLatch(1);
        doAnswer(inv -> {
            smtpStarted.countDown();
            smtpGate.await(5, TimeUnit.SECONDS);
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        long startMs = System.currentTimeMillis();
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", slowUser.getEmail()))))
            .andExpect(status().isOk());
        long elapsedMs = System.currentTimeMillis() - startMs;

        // HTTP response returned without waiting for SMTP gate to be released
        assertThat(smtpStarted.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(elapsedMs).isLessThan(1500L);
        smtpGate.countDown();

        // Async mail failure returns 200 OK to HTTP caller and safely invalidates ONLY the failed token
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        User failUser = createUser("pr-fail-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Fail User", UserStatus.ACTIVE, null);
        doThrow(new MailSendException("SMTP timeout")).when(mailSender).send(any(MimeMessage.class));

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", failUser.getEmail()))))
            .andExpect(status().isOk());

        verify(mailSender, timeout(5000)).send(any(MimeMessage.class));
        PasswordResetToken failedToken = tokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(failUser.getId())
            .orElseThrow();
        long waitDeadline = System.currentTimeMillis() + 3000;
        while (failedToken.getUsedAt() == null && System.currentTimeMillis() < waitDeadline) {
            Thread.sleep(25);
            failedToken = tokenRepository.findById(failedToken.getId()).orElseThrow();
        }
        assertThat(failedToken.getUsedAt()).isNotNull();

        // Targeted invalidation never touches newer tokens or another user's token
        PasswordResetToken older = tokenRepository.saveAndFlush(PasswordResetToken.builder()
            .user(failUser)
            .tokenHash(PasswordResetService.sha256Hex("older-" + UUID.randomUUID()))
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .build());
        PasswordResetToken newer = tokenRepository.saveAndFlush(PasswordResetToken.builder()
            .user(failUser)
            .tokenHash(PasswordResetService.sha256Hex("newer-" + UUID.randomUUID()))
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .build());
        PasswordResetToken otherUserToken = tokenRepository.saveAndFlush(PasswordResetToken.builder()
            .user(slowUser)
            .tokenHash(PasswordResetService.sha256Hex("other-" + UUID.randomUUID()))
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .build());

        passwordResetMailService.invalidateFailedToken(older.getId());
        assertThat(tokenRepository.findById(older.getId()).orElseThrow().getUsedAt()).isNotNull();
        assertThat(tokenRepository.findById(newer.getId()).orElseThrow().getUsedAt()).isNull();
        assertThat(tokenRepository.findById(otherUserToken.getId()).orElseThrow().getUsedAt()).isNull();

        // Rollback transaction must NEVER send email
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        User rollbackUser = createUser("pr-rb-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Rollback User", UserStatus.ACTIVE, null);
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.executeWithoutResult(status -> {
            passwordResetService.requestPasswordReset(
                ForgotPasswordRequest.builder().email(rollbackUser.getEmail()).build(),
                "198.51.100.77"
            );
            status.setRollbackOnly();
        });
        verify(mailSender, after(200).never()).send(any(MimeMessage.class));
        assertThat(tokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(rollbackUser.getId())).isEmpty();
    }

    @Test
    void spoofedForwardedHeaderIsIgnoredUnlessFromTrustedProxyAndStorageRemainsBounded() throws Exception {
        int origIpMax = passwordResetProperties.getIpMaxRequestsPerHour();
        int origTrackedMax = passwordResetProperties.getIpMaxTrackedEntries();
        List<String> origTrustedProxies = new ArrayList<>(passwordResetProperties.getTrustedProxies());
        String missingEmail = "ratelimit-" + UUID.randomUUID() + "@smartshop.local";

        try {
            passwordResetProperties.setIpMaxRequestsPerHour(2);
            passwordResetProperties.setTrustedProxies(List.of());

            // Spoofed X-Forwarded-For must be ignored when remoteAddr is not a trusted proxy
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("198.51.100.10"); return req; })
                    .header("X-Forwarded-For", "1.1.1.1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isOk());

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("198.51.100.10"); return req; })
                    .header("X-Forwarded-For", "2.2.2.2")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isOk());

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("198.51.100.10"); return req; })
                    .header("X-Forwarded-For", "3.3.3.3")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_REQUESTS"));

            // Configure explicit trusted proxy -> forwarded client IP is used only from that proxy
            passwordResetService.clearIpRateLimits();
            passwordResetProperties.setTrustedProxies(List.of("10.0.0.1"));

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("10.0.0.1"); return req; })
                    .header("X-Forwarded-For", "203.0.113.50")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isOk());

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("10.0.0.1"); return req; })
                    .header("X-Forwarded-For", "99.99.99.99, 203.0.113.50, 10.0.0.1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isOk());

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("10.0.0.1"); return req; })
                    .header("X-Forwarded-For", "203.0.113.50")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isTooManyRequests());

            // Different client behind same trusted proxy is not blocked
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("10.0.0.1"); return req; })
                    .header("X-Forwarded-For", "203.0.113.51")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isOk());

            // Bounded IP storage preserves active entries, rejects new untracked IPs with 429, and admits after expiry
            passwordResetService.clearIpRateLimits();
            passwordResetProperties.setIpMaxTrackedEntries(3);

            for (int i = 1; i <= 3; i++) {
                final String ip = "192.0.2." + i;
                mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .with(req -> { req.setRemoteAddr(ip); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                    .andExpect(status().isOk());
            }
            assertThat(passwordResetService.getTrackedIpCount()).isEqualTo(3);

            // Untracked IP when capacity is full must receive 429 without evicting active IPs
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("192.0.2.99"); return req; })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_REQUESTS"));
            assertThat(passwordResetService.getTrackedIpCount()).isEqualTo(3);

            // Existing tracked IP (192.0.2.1) retains its 1st request history: 2nd passes, 3rd gets 429
            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("192.0.2.1"); return req; })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isOk());

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("192.0.2.1"); return req; })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isTooManyRequests());

            // Expired entries are purged cleanly and new IPs can then be admitted
            passwordResetService.purgeExpiredIpEntries(Instant.now().plus(2, ChronoUnit.HOURS));
            assertThat(passwordResetService.getTrackedIpCount()).isZero();

            mockMvc.perform(post("/api/v1/auth/forgot-password")
                    .with(req -> { req.setRemoteAddr("192.0.2.99"); return req; })
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                .andExpect(status().isOk());

            // Concurrent distinct IPs cannot exceed ipMaxTrackedEntries
            passwordResetService.clearIpRateLimits();
            passwordResetProperties.setIpMaxTrackedEntries(5);
            ExecutorService ipPool = Executors.newFixedThreadPool(10);
            CountDownLatch ipReady = new CountDownLatch(10);
            CountDownLatch ipStart = new CountDownLatch(1);
            List<Integer> ipStatuses = Collections.synchronizedList(new ArrayList<>());
            try {
                List<Future<?>> ipFutures = new ArrayList<>();
                for (int i = 1; i <= 10; i++) {
                    final String ip = "198.18.0." + i;
                    ipFutures.add(ipPool.submit(() -> {
                        ipReady.countDown();
                        ipStart.await();
                        MvcResult res = mockMvc.perform(post("/api/v1/auth/forgot-password")
                                .with(req -> { req.setRemoteAddr(ip); return req; })
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of("email", missingEmail))))
                            .andReturn();
                        ipStatuses.add(res.getResponse().getStatus());
                        return null;
                    }));
                }
                ipReady.await();
                ipStart.countDown();
                for (Future<?> f : ipFutures) {
                    f.get();
                }
            } finally {
                ipPool.shutdownNow();
            }
            assertThat(passwordResetService.getTrackedIpCount()).isEqualTo(5);
            assertThat(ipStatuses.stream().filter(s -> s == 200).count()).isEqualTo(5);
            assertThat(ipStatuses.stream().filter(s -> s == 429).count()).isEqualTo(5);
        } finally {
            passwordResetProperties.setIpMaxRequestsPerHour(origIpMax);
            passwordResetProperties.setIpMaxTrackedEntries(origTrackedMax);
            passwordResetProperties.setTrustedProxies(origTrustedProxies);
            passwordResetService.clearIpRateLimits();
        }
    }

    private String captureSentToken() throws Exception {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(5000)).send(captor.capture());
        String html = String.valueOf(captor.getValue().getContent());
        Matcher matcher = TOKEN_PATTERN.matcher(html);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private User createUser(String email, String fullName, UserStatus status, LocalDateTime deletedAt) {
        User user = userRepository.saveAndFlush(User.builder()
            .email(email)
            .passwordHash(passwordEncoder.encode(INITIAL_PASSWORD))
            .fullName(fullName)
            .status(status)
            .emailVerified(Boolean.TRUE)
            .tokenVersion(0)
            .deletedAt(deletedAt)
            .build());
        Role role = roleRepository.findByName("CUSTOMER").orElseThrow();
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }
}
