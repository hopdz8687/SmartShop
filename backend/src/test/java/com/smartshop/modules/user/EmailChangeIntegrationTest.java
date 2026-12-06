package com.smartshop.modules.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.user.entity.EmailChangeRequest;
import com.smartshop.modules.user.entity.EmailChangeStatus;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.EmailChangeRequestRepository;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.modules.user.service.EmailChangeService;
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
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class EmailChangeIntegrationTest {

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
    private EmailChangeRequestRepository requestRepository;

    @Autowired
    private EmailChangeService emailChangeService;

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
    private String jwtA;
    private String jwtB;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userA = createUser("ec-a-" + suffix + "@smartshop.local", "User A", INITIAL_PASSWORD, false);
        userB = createUser("ec-b-" + suffix + "@smartshop.local", "User B", INITIAL_PASSWORD, true);

        jwtA = jwtService.generateToken(userA.getId(), userA.getEmail(), List.of("CUSTOMER"), 0);
        jwtB = jwtService.generateToken(userB.getId(), userB.getEmail(), List.of("CUSTOMER"), 0);
    }

    @Test
    void requestStatusConfirmAndJwtInvalidationWorkEndToEnd() throws Exception {
        String newEmail = "ec-new-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local";

        // Validation & password checks
        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", "not-an-email",
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", newEmail,
                    "currentPassword", "WrongPassword!"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_CURRENT_PASSWORD"));

        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", userA.getEmail(),
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_UNCHANGED"));

        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", userB.getEmail(),
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_ALREADY_EXISTS"));

        // Account without local password is rejected
        User noPwdUser = createUser("ec-nopwd-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "No Pwd", "", false);
        String noPwdJwt = jwtService.generateToken(noPwdUser.getId(), noPwdUser.getEmail(), List.of("CUSTOMER"), 0);
        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + noPwdJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", newEmail,
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("LOCAL_PASSWORD_REQUIRED"));

        // Valid request
        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", newEmail,
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.hasPendingRequest").value(true))
            .andExpect(jsonPath("$.data.newEmail").value(newEmail))
            .andExpect(jsonPath("$.data.tokenHash").doesNotExist());

        // Email unchanged before confirm; status visible only to owner
        assertThat(userRepository.findById(userA.getId()).orElseThrow().getEmail()).isEqualTo(userA.getEmail());
        mockMvc.perform(get("/api/v1/account/email-change/status")
                .header("Authorization", "Bearer " + jwtB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.hasPendingRequest").value(false));

        String rawToken = captureFirstToken();
        String expectedHash = EmailChangeService.sha256Hex(rawToken);
        EmailChangeRequest stored = requestRepository.findByTokenHash(expectedHash).orElseThrow();
        assertThat(stored.getTokenHash()).isEqualTo(expectedHash);
        assertThat(stored.getTokenHash()).isNotEqualTo(rawToken);

        // User B cannot confirm User A's token
        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + jwtB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawToken))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_CHANGE_FORBIDDEN"));

        // Confirm by User A succeeds -> email updated, emailVerified=true, tokenVersion incremented, 2 notices sent
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawToken))))
            .andExpect(status().isOk());

        User updated = userRepository.findById(userA.getId()).orElseThrow();
        assertThat(updated.getEmail()).isEqualTo(newEmail);
        assertThat(updated.getEmailVerified()).isTrue();
        assertThat(updated.getTokenVersion()).isEqualTo(1);
        assertThat(requestRepository.findById(stored.getId()).orElseThrow().getStatus())
            .isEqualTo(EmailChangeStatus.COMPLETED);

        // Both old-email security notice and new-email confirmation notice sent async
        verify(mailSender, timeout(5000).times(2)).send(any(MimeMessage.class));

        // Old JWT is immediately rejected
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + jwtA))
            .andExpect(status().isUnauthorized());

        // Login with newEmail works
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", newEmail,
                    "password", INITIAL_PASSWORD
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // Replay of used token fails
        String freshJwtA = jwtService.generateToken(updated.getId(), updated.getEmail(), List.of("CUSTOMER"), 1);
        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + freshJwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", rawToken))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN"));
    }

    @Test
    void cancelInvalidExpiredAndReplacedRequestsCannotBeConfirmed() throws Exception {
        String newEmail = "ec-cancel-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local";

        // Create request and cancel it
        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", newEmail,
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isOk());

        String cancelledRaw = captureFirstToken();
        mockMvc.perform(delete("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtA))
            .andExpect(status().isOk());

        // Email & tokenVersion untouched
        User afterCancel = userRepository.findById(userA.getId()).orElseThrow();
        assertThat(afterCancel.getEmail()).isEqualTo(userA.getEmail());
        assertThat(afterCancel.getTokenVersion()).isZero();

        // Cancelled token cannot be confirmed
        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", cancelledRaw))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN"));

        // Expired token & wrong token rejected
        String expiredRaw = "expired-ec-" + UUID.randomUUID();
        requestRepository.saveAndFlush(EmailChangeRequest.builder()
            .user(userA)
            .oldEmail(userA.getEmail())
            .newEmail(newEmail)
            .tokenHash(EmailChangeService.sha256Hex(expiredRaw))
            .status(EmailChangeStatus.PENDING)
            .expiresAt(LocalDateTime.now().minusMinutes(1))
            .build());

        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", expiredRaw))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN"));

        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", "wrong-token"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN"));

        // Old pending request (> 60s ago) is cancelled when a new request is created
        String oldRaw = "old-ec-" + UUID.randomUUID();
        EmailChangeRequest oldPending = requestRepository.saveAndFlush(EmailChangeRequest.builder()
            .user(userB)
            .oldEmail(userB.getEmail())
            .newEmail("ec-b1-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local")
            .tokenHash(EmailChangeService.sha256Hex(oldRaw))
            .status(EmailChangeStatus.PENDING)
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .createdAt(LocalDateTime.now().minusMinutes(5))
            .build());

        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + jwtB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", "ec-b2-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isOk());

        assertThat(requestRepository.findById(oldPending.getId()).orElseThrow().getStatus())
            .isEqualTo(EmailChangeStatus.CANCELLED);

        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + jwtB)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", oldRaw))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN"));
    }

    @Test
    void cooldownHourlyLimitConcurrentConfirmRaceAndNoticeFailureSafety() throws Exception {
        // 1. Two accounts concurrently confirming the SAME newEmail -> exactly 1 succeeds (200) and 1 fails (409)
        String sharedNewEmail = "ec-race-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local";
        String rawTokenA = "race-a-" + UUID.randomUUID();
        String rawTokenB = "race-b-" + UUID.randomUUID();

        EmailChangeRequest reqA = requestRepository.saveAndFlush(EmailChangeRequest.builder()
            .user(userA)
            .oldEmail(userA.getEmail())
            .newEmail(sharedNewEmail)
            .tokenHash(EmailChangeService.sha256Hex(rawTokenA))
            .status(EmailChangeStatus.PENDING)
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .createdAt(LocalDateTime.now().minusMinutes(5))
            .build());
        EmailChangeRequest reqB = requestRepository.saveAndFlush(EmailChangeRequest.builder()
            .user(userB)
            .oldEmail(userB.getEmail())
            .newEmail(sharedNewEmail)
            .tokenHash(EmailChangeService.sha256Hex(rawTokenB))
            .status(EmailChangeStatus.PENDING)
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .createdAt(LocalDateTime.now().minusMinutes(5))
            .build());

        ExecutorService racePool = Executors.newFixedThreadPool(2);
        CountDownLatch raceReady = new CountDownLatch(2);
        CountDownLatch raceStart = new CountDownLatch(1);
        List<Integer> raceStatuses = Collections.synchronizedList(new ArrayList<>());
        try {
            Future<?> fA = racePool.submit(() -> {
                raceReady.countDown();
                raceStart.await();
                MvcResult res = mockMvc.perform(post("/api/v1/account/email-change/confirm")
                        .header("Authorization", "Bearer " + jwtA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", rawTokenA))))
                    .andReturn();
                raceStatuses.add(res.getResponse().getStatus());
                return null;
            });
            Future<?> fB = racePool.submit(() -> {
                raceReady.countDown();
                raceStart.await();
                MvcResult res = mockMvc.perform(post("/api/v1/account/email-change/confirm")
                        .header("Authorization", "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", rawTokenB))))
                    .andReturn();
                raceStatuses.add(res.getResponse().getStatus());
                return null;
            });
            raceReady.await();
            raceStart.countDown();
            fA.get();
            fB.get();
        } finally {
            racePool.shutdownNow();
        }

        assertThat(raceStatuses).containsExactlyInAnyOrder(200, 409);
        EmailChangeRequest reloadedA = requestRepository.findById(reqA.getId()).orElseThrow();
        EmailChangeRequest reloadedB = requestRepository.findById(reqB.getId()).orElseThrow();
        assertThat(List.of(reloadedA.getStatus(), reloadedB.getStatus()))
            .containsExactlyInAnyOrder(EmailChangeStatus.COMPLETED, EmailChangeStatus.PENDING);

        // 2. Concurrent requestEmailChange for same user -> 1 succeeds, others hit 429 cooldown
        User concUser = createUser("ec-conc-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Conc User", INITIAL_PASSWORD, false);
        String concJwt = jwtService.generateToken(concUser.getId(), concUser.getEmail(), List.of("CUSTOMER"), 0);

        ExecutorService reqPool = Executors.newFixedThreadPool(4);
        CountDownLatch reqReady = new CountDownLatch(4);
        CountDownLatch reqStart = new CountDownLatch(1);
        List<Integer> reqStatuses = Collections.synchronizedList(new ArrayList<>());
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                final String target = "ec-c" + i + "-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local";
                futures.add(reqPool.submit(() -> {
                    reqReady.countDown();
                    reqStart.await();
                    MvcResult res = mockMvc.perform(post("/api/v1/account/email-change/request")
                            .header("Authorization", "Bearer " + concJwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                "newEmail", target,
                                "currentPassword", INITIAL_PASSWORD
                            ))))
                        .andReturn();
                    reqStatuses.add(res.getResponse().getStatus());
                    return null;
                }));
            }
            reqReady.await();
            reqStart.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            reqPool.shutdownNow();
        }
        assertThat(reqStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(reqStatuses.stream().filter(s -> s == 429).count()).isEqualTo(3);

        // 3. Hourly limit (5/hour)
        User limitUser = createUser("ec-lim-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Limit User", INITIAL_PASSWORD, false);
        String limitJwt = jwtService.generateToken(limitUser.getId(), limitUser.getEmail(), List.of("CUSTOMER"), 0);
        for (int i = 0; i < 5; i++) {
            requestRepository.saveAndFlush(EmailChangeRequest.builder()
                .user(limitUser)
                .oldEmail(limitUser.getEmail())
                .newEmail("ec-lim-t" + i + "@smartshop.local")
                .tokenHash(EmailChangeService.sha256Hex("lim-" + i + "-" + UUID.randomUUID()))
                .status(EmailChangeStatus.CANCELLED)
                .expiresAt(LocalDateTime.now().plusMinutes(15))
                .createdAt(LocalDateTime.now().minusMinutes(10 + i))
                .build());
        }
        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + limitJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", "ec-lim-over@smartshop.local",
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_CHANGE_RATE_LIMIT"));

        // 4. Non-blocking SMTP, rollback safety, and notice failure does NOT roll back committed email change
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        CountDownLatch smtpStarted = new CountDownLatch(1);
        CountDownLatch smtpGate = new CountDownLatch(1);
        doAnswer(inv -> {
            smtpStarted.countDown();
            smtpGate.await(5, TimeUnit.SECONDS);
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        User slowUser = createUser("ec-slow-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Slow User", INITIAL_PASSWORD, false);
        String slowJwt = jwtService.generateToken(slowUser.getId(), slowUser.getEmail(), List.of("CUSTOMER"), 0);
        long t0 = System.currentTimeMillis();
        mockMvc.perform(post("/api/v1/account/email-change/request")
                .header("Authorization", "Bearer " + slowJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newEmail", "ec-slow-new-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
                    "currentPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isOk());
        assertThat(smtpStarted.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(System.currentTimeMillis() - t0).isLessThan(1500L);
        smtpGate.countDown();

        // Rollback never sends email
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));
        User rbUser = createUser("ec-rb-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local",
            "Rollback User", INITIAL_PASSWORD, false);
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.executeWithoutResult(status -> {
            emailChangeService.requestEmailChange(
                rbUser.getId(),
                com.smartshop.modules.user.dto.CreateEmailChangeRequest.builder()
                    .newEmail("ec-rb-new@smartshop.local")
                    .currentPassword(INITIAL_PASSWORD)
                    .build()
            );
            status.setRollbackOnly();
        });
        verify(mailSender, after(200).never()).send(any(MimeMessage.class));

        // Security notice failure does NOT roll back confirmed email change
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(MimeMessage.class));
        String noticeFailRaw = "nf-" + UUID.randomUUID();
        String noticeFailNewEmail = "ec-nf-new-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local";
        requestRepository.saveAndFlush(EmailChangeRequest.builder()
            .user(rbUser)
            .oldEmail(rbUser.getEmail())
            .newEmail(noticeFailNewEmail)
            .tokenHash(EmailChangeService.sha256Hex(noticeFailRaw))
            .status(EmailChangeStatus.PENDING)
            .expiresAt(LocalDateTime.now().plusMinutes(15))
            .build());
        String rbJwt = jwtService.generateToken(rbUser.getId(), rbUser.getEmail(), List.of("CUSTOMER"), 0);
        mockMvc.perform(post("/api/v1/account/email-change/confirm")
                .header("Authorization", "Bearer " + rbJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", noticeFailRaw))))
            .andExpect(status().isOk());

        assertThat(userRepository.findById(rbUser.getId()).orElseThrow().getEmail()).isEqualTo(noticeFailNewEmail);
    }

    private String captureFirstToken() throws Exception {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, timeout(5000)).send(captor.capture());
        String html = String.valueOf(captor.getValue().getContent());
        Matcher matcher = TOKEN_PATTERN.matcher(html);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private User createUser(String email, String fullName, String rawPassword, boolean emailVerified) {
        String encoded = (rawPassword == null || rawPassword.isBlank())
            ? ""
            : passwordEncoder.encode(rawPassword);
        User user = userRepository.saveAndFlush(User.builder()
            .email(email)
            .passwordHash(encoded)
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
