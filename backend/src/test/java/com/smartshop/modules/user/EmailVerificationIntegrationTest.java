package com.smartshop.modules.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.user.entity.EmailVerificationToken;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.EmailVerificationTokenRepository;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.modules.user.service.EmailVerificationService;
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

import java.time.LocalDateTime;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class EmailVerificationIntegrationTest {

    private static final String INITIAL_PASSWORD = "Password123!";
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
    private EmailVerificationTokenRepository tokenRepository;

    @Autowired
    private EmailVerificationService emailVerificationService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private JavaMailSender mailSender;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private User userA;
    private User userB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userA = createUser("ev-a-" + suffix + "@smartshop.local", "User A", false);
        userB = createUser("ev-b-" + suffix + "@smartshop.local", "User B", false);

        tokenA = jwtService.generateToken(userA.getId(), userA.getEmail(), List.of("CUSTOMER"), 0);
        tokenB = jwtService.generateToken(userB.getId(), userB.getEmail(), List.of("CUSTOMER"), 0);
    }

    @Test
    void requestAndConfirmVerificationUpdatesEmailVerifiedWithoutChangingEmailOrTokenVersion() throws Exception {
        // Guest cannot call endpoints
        mockMvc.perform(post("/api/v1/account/email-verification/request"))
            .andExpect(status().isUnauthorized());

        // Legacy unverified account works normally
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.emailVerified").value(false));

        // Request verification
        mockMvc.perform(post("/api/v1/account/email-verification/request")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));

        String rawToken = captureSentToken();
        String expectedHash = EmailVerificationService.sha256Hex(rawToken);
        EmailVerificationToken stored = tokenRepository.findByTokenHash(expectedHash).orElseThrow();
        assertThat(stored.getTokenHash()).isEqualTo(expectedHash);
        assertThat(stored.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(stored.getUsedAt()).isNull();

        // User B cannot confirm User A's token
        mockMvc.perform(post("/api/v1/account/email-verification/confirm")
                .header("Authorization", "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawToken))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_VERIFICATION_FORBIDDEN"));

        // User A confirms successfully
        mockMvc.perform(post("/api/v1/account/email-verification/confirm")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawToken))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.emailVerified").value(true))
            .andExpect(jsonPath("$.data.email").value(userA.getEmail()));

        User updated = userRepository.findById(userA.getId()).orElseThrow();
        assertThat(updated.getEmailVerified()).isTrue();
        assertThat(updated.getTokenVersion()).isZero();
        assertThat(tokenRepository.findById(stored.getId()).orElseThrow().getUsedAt()).isNotNull();

        // Replay of used token fails
        mockMvc.perform(post("/api/v1/account/email-verification/confirm")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawToken))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_VERIFICATION_TOKEN"));

        // Already verified user cannot request again
        mockMvc.perform(post("/api/v1/account/email-verification/request")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_ALREADY_VERIFIED"));

        // Verified status persists after profile update and failed invalid token confirm
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("fullName", "User A Updated"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.emailVerified").value(true));
    }

    @Test
    void invalidAndExpiredTokensAreRejected() throws Exception {
        String rawExpired = "expired-ev-" + UUID.randomUUID();
        tokenRepository.saveAndFlush(EmailVerificationToken.builder()
            .user(userA)
            .email(userA.getEmail())
            .tokenHash(EmailVerificationService.sha256Hex(rawExpired))
            .expiresAt(LocalDateTime.now().minusMinutes(1))
            .build());

        mockMvc.perform(post("/api/v1/account/email-verification/confirm")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawExpired))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_VERIFICATION_TOKEN"));

        mockMvc.perform(post("/api/v1/account/email-verification/confirm")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", "non-existent-token"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_VERIFICATION_TOKEN"));
    }

    @Test
    void resendInvalidatesOldTokenAndEnforcesCooldownAndHourlyLimit() throws Exception {
        // Insert an older unused token (> 60s ago)
        String oldRaw = "old-ev-" + UUID.randomUUID();
        EmailVerificationToken oldToken = tokenRepository.saveAndFlush(EmailVerificationToken.builder()
            .user(userA)
            .email(userA.getEmail())
            .tokenHash(EmailVerificationService.sha256Hex(oldRaw))
            .expiresAt(LocalDateTime.now().plusMinutes(30))
            .createdAt(LocalDateTime.now().minusMinutes(5))
            .build());

        // Resend succeeds and invalidates oldToken
        mockMvc.perform(post("/api/v1/account/email-verification/request")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isOk());

        assertThat(tokenRepository.findById(oldToken.getId()).orElseThrow().getUsedAt()).isNotNull();
        verify(mailSender, timeout(5000)).send(any(MimeMessage.class));

        // Confirming oldToken must fail
        mockMvc.perform(post("/api/v1/account/email-verification/confirm")
                .header("Authorization", "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", oldRaw))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_VERIFICATION_TOKEN"));

        // Immediate resend hits 60s cooldown
        mockMvc.perform(post("/api/v1/account/email-verification/request")
                .header("Authorization", "Bearer " + tokenA))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_VERIFICATION_COOLDOWN"));

        // User B has 5 tokens in the last hour (last one > 60s ago) -> hits hourly limit
        for (int i = 0; i < 5; i++) {
            tokenRepository.saveAndFlush(EmailVerificationToken.builder()
                .user(userB)
                .email(userB.getEmail())
                .tokenHash(EmailVerificationService.sha256Hex("hist-ev-" + i + "-" + UUID.randomUUID()))
                .expiresAt(LocalDateTime.now().plusMinutes(30))
                .usedAt(LocalDateTime.now().minusMinutes(10))
                .createdAt(LocalDateTime.now().minusMinutes(10 + i))
                .build());
        }

        mockMvc.perform(post("/api/v1/account/email-verification/request")
                .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_VERIFICATION_RATE_LIMIT"));
    }

    @Test
    void concurrentRequestsAsyncNonBlockingRollbackAndSmtpFailureAreHandledSafely() throws Exception {
        // 1. Concurrent requests serialize via User lock: at most 1 succeeds and 1 unused token exists
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Integer> statuses = Collections.synchronizedList(new ArrayList<>());

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    MvcResult res = mockMvc.perform(post("/api/v1/account/email-verification/request")
                            .header("Authorization", "Bearer " + tokenA))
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

        assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 429).count()).isEqualTo(3);

        // 2. HTTP response does not wait for SMTP
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        CountDownLatch smtpStarted = new CountDownLatch(1);
        CountDownLatch smtpGate = new CountDownLatch(1);
        doAnswer(inv -> {
            smtpStarted.countDown();
            smtpGate.await(5, TimeUnit.SECONDS);
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        long startMs = System.currentTimeMillis();
        mockMvc.perform(post("/api/v1/account/email-verification/request")
                .header("Authorization", "Bearer " + tokenB))
            .andExpect(status().isOk());
        long elapsedMs = System.currentTimeMillis() - startMs;

        assertThat(smtpStarted.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(elapsedMs).isLessThan(1500L);
        smtpGate.countDown();

        // 3. Async SMTP failure does not fail HTTP response and safely invalidates the failed token
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        User failUser = createUser("ev-fail-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Fail User", false);
        String failJwt = jwtService.generateToken(failUser.getId(), failUser.getEmail(), List.of("CUSTOMER"), 0);
        doThrow(new MailSendException("SMTP error")).when(mailSender).send(any(MimeMessage.class));

        mockMvc.perform(post("/api/v1/account/email-verification/request")
                .header("Authorization", "Bearer " + failJwt))
            .andExpect(status().isOk());

        verify(mailSender, timeout(5000)).send(any(MimeMessage.class));
        EmailVerificationToken failedToken = tokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(failUser.getId())
            .orElseThrow();
        long deadline = System.currentTimeMillis() + 3000;
        while (failedToken.getUsedAt() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(25);
            failedToken = tokenRepository.findById(failedToken.getId()).orElseThrow();
        }
        assertThat(failedToken.getUsedAt()).isNotNull();

        // 4. Transaction rollback never sends email
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        User rbUser = createUser("ev-rb-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Rollback User", false);
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.executeWithoutResult(status -> {
            emailVerificationService.requestVerification(rbUser.getId());
            status.setRollbackOnly();
        });
        verify(mailSender, after(200).never()).send(any(MimeMessage.class));
        assertThat(tokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(rbUser.getId())).isEmpty();
    }

    private String captureSentToken() throws Exception {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(5000)).send(captor.capture());
        String html = String.valueOf(captor.getValue().getContent());
        Matcher matcher = TOKEN_PATTERN.matcher(html);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private User createUser(String email, String fullName, boolean emailVerified) {
        User user = userRepository.saveAndFlush(User.builder()
            .email(email)
            .passwordHash(passwordEncoder.encode(INITIAL_PASSWORD))
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .emailVerified(emailVerified)
            .tokenVersion(0)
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
