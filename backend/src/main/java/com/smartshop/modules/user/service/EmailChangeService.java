package com.smartshop.modules.user.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.DuplicateResourceException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.auth.service.PasswordResetService;
import com.smartshop.modules.user.config.EmailChangeProperties;
import com.smartshop.modules.user.dto.ConfirmEmailChangeRequest;
import com.smartshop.modules.user.dto.CreateEmailChangeRequest;
import com.smartshop.modules.user.dto.EmailChangeStatusResponse;
import com.smartshop.modules.user.entity.EmailChangeRequest;
import com.smartshop.modules.user.entity.EmailChangeStatus;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.EmailChangeRequestRepository;
import com.smartshop.modules.user.repository.EmailVerificationTokenRepository;
import com.smartshop.modules.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;

@Service
public class EmailChangeService {

    private static final Logger log = LoggerFactory.getLogger(EmailChangeService.class);
    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String INVALID_TOKEN_MESSAGE = "Invalid or expired email change token";

    private final UserRepository userRepository;
    private final EmailChangeRequestRepository requestRepository;
    private final EmailVerificationTokenRepository verificationTokenRepository;
    private final EmailChangeMailService mailService;
    private final EmailChangeProperties properties;
    private final PasswordEncoder passwordEncoder;

    public EmailChangeService(
        UserRepository userRepository,
        EmailChangeRequestRepository requestRepository,
        EmailVerificationTokenRepository verificationTokenRepository,
        EmailChangeMailService mailService,
        EmailChangeProperties properties,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.requestRepository = requestRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.mailService = mailService;
        this.properties = properties;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public EmailChangeStatusResponse requestEmailChange(Long userId, CreateEmailChangeRequest request) {
        if (!mailService.isMailReady()) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "EMAIL_CHANGE_UNAVAILABLE",
                "Email change service is currently unavailable"
            );
        }

        // Lock User first to serialize concurrent email-change requests for the same account
        User user = lockActiveUser(userId);
        verifyLocalPassword(user, request.getCurrentPassword());

        String normalizedNewEmail = request.getNewEmail().trim().toLowerCase(Locale.ROOT);
        if (normalizedNewEmail.equalsIgnoreCase(user.getEmail())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "EMAIL_UNCHANGED",
                "New email must be different from current email"
            );
        }
        if (userRepository.existsByEmail(normalizedNewEmail)) {
            throw new DuplicateResourceException("EMAIL_ALREADY_EXISTS", "Email is already registered");
        }

        LocalDateTime now = LocalDateTime.now();
        enforceCooldown(user.getId(), now);
        enforceHourlyLimits(user.getId(), normalizedNewEmail, now);

        requestRepository.cancelAllPendingByUserId(user.getId(), now);

        String rawToken = generateRawToken();
        String tokenHash = sha256Hex(rawToken);
        EmailChangeRequest changeRequest = EmailChangeRequest.builder()
            .user(user)
            .oldEmail(user.getEmail())
            .newEmail(normalizedNewEmail)
            .tokenHash(tokenHash)
            .status(EmailChangeStatus.PENDING)
            .expiresAt(now.plusMinutes(properties.getExpireMinutes()))
            .build();
        EmailChangeRequest saved = requestRepository.saveAndFlush(changeRequest);

        Long requestId = saved.getId();
        String targetFullName = user.getFullName();
        String confirmLink = buildConfirmLink(rawToken);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatchAsyncVerificationEmail(requestId, normalizedNewEmail, targetFullName, confirmLink);
                }
            });
        } else {
            dispatchAsyncVerificationEmail(requestId, normalizedNewEmail, targetFullName, confirmLink);
        }

        return EmailChangeStatusResponse.fromPending(saved);
    }

    @Transactional
    public void confirmEmailChange(Long currentUserId, ConfirmEmailChangeRequest request) {
        if (currentUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        String rawToken = request.getToken() == null ? "" : request.getToken().trim();
        if (rawToken.isEmpty()) {
            throw invalidTokenException();
        }

        String tokenHash = sha256Hex(rawToken);
        Long requestUserId = requestRepository.findUserIdByTokenHash(tokenHash)
            .orElseThrow(this::invalidTokenException);

        if (!requestUserId.equals(currentUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "EMAIL_CHANGE_FORBIDDEN",
                "You do not have permission to confirm this email change token"
            );
        }

        // Always lock User before EmailChangeRequest to match requestEmailChange lock order and avoid deadlocks.
        User user = lockActiveUser(currentUserId);
        EmailChangeRequest changeRequest = requestRepository.lockByTokenHashForUpdate(tokenHash)
            .orElseThrow(this::invalidTokenException);

        LocalDateTime now = LocalDateTime.now();
        if (changeRequest.getStatus() != EmailChangeStatus.PENDING
            || changeRequest.getUsedAt() != null
            || !changeRequest.getExpiresAt().isAfter(now)
            || !changeRequest.getOldEmail().equalsIgnoreCase(user.getEmail())) {
            throw invalidTokenException();
        }

        if (userRepository.existsByEmailAndIdNot(changeRequest.getNewEmail(), user.getId())) {
            throw new DuplicateResourceException("EMAIL_ALREADY_EXISTS", "Email is already registered");
        }

        String oldEmail = user.getEmail();
        String newEmail = changeRequest.getNewEmail();
        String targetFullName = user.getFullName();

        user.setEmail(newEmail);
        user.setEmailVerified(Boolean.TRUE);
        int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        user.setTokenVersion(currentVersion + 1);

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("EMAIL_ALREADY_EXISTS", "Email is already registered");
        }

        changeRequest.setStatus(EmailChangeStatus.COMPLETED);
        changeRequest.setUsedAt(now);
        requestRepository.saveAndFlush(changeRequest);
        verificationTokenRepository.markAllUnusedAsUsedByUserId(user.getId(), now);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatchAsyncSecurityNotices(oldEmail, newEmail, targetFullName);
                }
            });
        } else {
            dispatchAsyncSecurityNotices(oldEmail, newEmail, targetFullName);
        }
    }

    @Transactional(readOnly = true)
    public EmailChangeStatusResponse getEmailChangeStatus(Long userId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        return requestRepository
            .findTopByUserIdAndStatusOrderByCreatedAtDescIdDesc(userId, EmailChangeStatus.PENDING)
            .filter(req -> req.getExpiresAt().isAfter(LocalDateTime.now()))
            .map(EmailChangeStatusResponse::fromPending)
            .orElseGet(EmailChangeStatusResponse::empty);
    }

    @Transactional
    public void cancelPendingEmailChange(Long userId) {
        User user = lockActiveUser(userId);
        LocalDateTime now = LocalDateTime.now();
        int cancelled = requestRepository.cancelAllPendingByUserId(user.getId(), now);
        if (cancelled == 0) {
            throw new ResourceNotFoundException(
                "NO_PENDING_EMAIL_CHANGE",
                "No pending email change request found"
            );
        }
    }

    private void dispatchAsyncVerificationEmail(
        Long requestId,
        String newEmail,
        String fullName,
        String confirmLink
    ) {
        try {
            mailService.sendEmailChangeVerificationEmail(requestId, newEmail, fullName, confirmLink);
        } catch (TaskRejectedException ex) {
            log.error("Mail executor rejected email change task for requestId={}: {}", requestId, ex.getMessage());
            mailService.markRequestFailed(requestId);
        }
    }

    private void dispatchAsyncSecurityNotices(String oldEmail, String newEmail, String fullName) {
        try {
            mailService.sendEmailChangedNotifications(oldEmail, newEmail, fullName);
        } catch (TaskRejectedException ex) {
            log.error("Mail executor rejected email change security notice task: {}", ex.getMessage());
        }
    }

    private User lockActiveUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        User user = userRepository.lockByIdForUpdate(userId)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
        if (user.getDeletedAt() != null || user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "Account is not active");
        }
        return user;
    }

    private void verifyLocalPassword(User user, String currentPassword) {
        String passwordHash = user.getPasswordHash();
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "LOCAL_PASSWORD_REQUIRED",
                "Account does not have a local password configured"
            );
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, passwordHash)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_CURRENT_PASSWORD",
                "Current password is incorrect"
            );
        }
    }

    private void enforceCooldown(Long userId, LocalDateTime now) {
        long cooldownSeconds = properties.getCooldownSeconds();
        if (cooldownSeconds <= 0) {
            return;
        }
        requestRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(userId).ifPresent(latest -> {
            LocalDateTime allowedAt = latest.getCreatedAt().plusSeconds(cooldownSeconds);
            if (allowedAt.isAfter(now)) {
                long retryAfterSeconds = Math.max(1L, Duration.between(now, allowedAt).getSeconds());
                throw new BusinessException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "EMAIL_CHANGE_COOLDOWN",
                    "Please wait " + retryAfterSeconds + " seconds before requesting another email change"
                );
            }
        });
    }

    private void enforceHourlyLimits(Long userId, String newEmail, LocalDateTime now) {
        int maxPerHour = properties.getMaxRequestsPerHour();
        if (maxPerHour <= 0) {
            return;
        }
        LocalDateTime oneHourAgo = now.minusHours(1);
        if (requestRepository.countByUserIdAndCreatedAtAfter(userId, oneHourAgo) >= maxPerHour
            || requestRepository.countByNewEmailAndCreatedAtAfter(newEmail, oneHourAgo) >= maxPerHour) {
            throw new BusinessException(
                HttpStatus.TOO_MANY_REQUESTS,
                "EMAIL_CHANGE_RATE_LIMIT",
                "Maximum email change requests per hour reached. Please try again later"
            );
        }
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String buildConfirmLink(String rawToken) {
        String baseUrl = properties.getFrontendBaseUrl() == null
            ? "http://localhost:5173"
            : properties.getFrontendBaseUrl().trim();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/confirm-email-change?token=" + rawToken;
    }

    private BusinessException invalidTokenException() {
        return new BusinessException(
            HttpStatus.BAD_REQUEST,
            "INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN",
            INVALID_TOKEN_MESSAGE
        );
    }

    public static String sha256Hex(String rawToken) {
        return PasswordResetService.sha256Hex(rawToken);
    }
}
