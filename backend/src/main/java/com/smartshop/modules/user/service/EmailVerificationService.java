package com.smartshop.modules.user.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.auth.service.PasswordResetService;
import com.smartshop.modules.user.config.EmailVerificationProperties;
import com.smartshop.modules.user.dto.ConfirmEmailVerificationRequest;
import com.smartshop.modules.user.dto.UserResponse;
import com.smartshop.modules.user.entity.EmailVerificationToken;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.EmailVerificationTokenRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String INVALID_TOKEN_MESSAGE = "Invalid or expired email verification token";

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final EmailVerificationTokenRepository tokenRepository;
    private final EmailVerificationMailService mailService;
    private final EmailVerificationProperties properties;

    public EmailVerificationService(
        UserRepository userRepository,
        UserRoleRepository userRoleRepository,
        EmailVerificationTokenRepository tokenRepository,
        EmailVerificationMailService mailService,
        EmailVerificationProperties properties
    ) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.tokenRepository = tokenRepository;
        this.mailService = mailService;
        this.properties = properties;
    }

    @Transactional
    public void requestVerification(Long userId) {
        if (!mailService.isMailReady()) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "EMAIL_VERIFICATION_UNAVAILABLE",
                "Email verification service is currently unavailable"
            );
        }

        User user = lockActiveUser(userId);
        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "EMAIL_ALREADY_VERIFIED",
                "Email is already verified"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        enforceCooldown(user.getId(), now);
        enforceHourlyLimit(user.getId(), now);

        tokenRepository.markAllUnusedAsUsedByUserId(user.getId(), now);

        String rawToken = generateRawToken();
        String tokenHash = sha256Hex(rawToken);
        EmailVerificationToken token = EmailVerificationToken.builder()
            .user(user)
            .email(user.getEmail())
            .tokenHash(tokenHash)
            .expiresAt(now.plusMinutes(properties.getExpireMinutes()))
            .build();
        EmailVerificationToken saved = tokenRepository.saveAndFlush(token);

        Long tokenId = saved.getId();
        String targetEmail = user.getEmail();
        String targetName = user.getFullName();
        String verifyLink = buildVerifyLink(rawToken);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatchAsyncEmail(tokenId, targetEmail, targetName, verifyLink);
                }
            });
        } else {
            dispatchAsyncEmail(tokenId, targetEmail, targetName, verifyLink);
        }
    }

    @Transactional
    public UserResponse confirmVerification(Long currentUserId, ConfirmEmailVerificationRequest request) {
        if (currentUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        String rawToken = request.getToken() == null ? "" : request.getToken().trim();
        if (rawToken.isEmpty()) {
            throw invalidTokenException();
        }

        String tokenHash = sha256Hex(rawToken);
        Long tokenUserId = tokenRepository.findUserIdByTokenHash(tokenHash)
            .orElseThrow(this::invalidTokenException);

        if (!tokenUserId.equals(currentUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "EMAIL_VERIFICATION_FORBIDDEN",
                "You do not have permission to confirm this verification token"
            );
        }

        // Always lock User before EmailVerificationToken to match requestVerification lock order and avoid deadlocks.
        User user = lockActiveUser(currentUserId);
        EmailVerificationToken token = tokenRepository.lockByTokenHashForUpdate(tokenHash)
            .orElseThrow(this::invalidTokenException);

        LocalDateTime now = LocalDateTime.now();
        if (token.getUsedAt() != null
            || !token.getExpiresAt().isAfter(now)
            || !token.getEmail().equalsIgnoreCase(user.getEmail())) {
            throw invalidTokenException();
        }

        user.setEmailVerified(Boolean.TRUE);
        User savedUser = userRepository.saveAndFlush(user);

        token.setUsedAt(now);
        tokenRepository.saveAndFlush(token);
        tokenRepository.markAllUnusedAsUsedByUserId(user.getId(), now);

        return UserResponse.from(savedUser, loadRoleNames(savedUser.getId()));
    }

    private void dispatchAsyncEmail(Long tokenId, String toEmail, String fullName, String verifyLink) {
        try {
            mailService.sendVerificationEmail(tokenId, toEmail, fullName, verifyLink);
        } catch (TaskRejectedException ex) {
            log.error("Mail executor rejected email verification task for tokenId={}: {}", tokenId, ex.getMessage());
            mailService.invalidateFailedToken(tokenId);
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

    private void enforceCooldown(Long userId, LocalDateTime now) {
        long cooldownSeconds = properties.getCooldownSeconds();
        if (cooldownSeconds <= 0) {
            return;
        }
        tokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(userId).ifPresent(latest -> {
            LocalDateTime allowedAt = latest.getCreatedAt().plusSeconds(cooldownSeconds);
            if (allowedAt.isAfter(now)) {
                long retryAfterSeconds = Math.max(1L, Duration.between(now, allowedAt).getSeconds());
                throw new BusinessException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "EMAIL_VERIFICATION_COOLDOWN",
                    "Please wait " + retryAfterSeconds + " seconds before requesting another verification email"
                );
            }
        });
    }

    private void enforceHourlyLimit(Long userId, LocalDateTime now) {
        int maxPerHour = properties.getMaxRequestsPerHour();
        if (maxPerHour <= 0) {
            return;
        }
        long recentCount = tokenRepository.countByUserIdAndCreatedAtAfter(userId, now.minusHours(1));
        if (recentCount >= maxPerHour) {
            throw new BusinessException(
                HttpStatus.TOO_MANY_REQUESTS,
                "EMAIL_VERIFICATION_RATE_LIMIT",
                "Maximum verification email requests per hour reached. Please try again later"
            );
        }
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String buildVerifyLink(String rawToken) {
        String baseUrl = properties.getFrontendBaseUrl() == null
            ? "http://localhost:5173"
            : properties.getFrontendBaseUrl().trim();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/verify-email?token=" + rawToken;
    }

    private BusinessException invalidTokenException() {
        return new BusinessException(
            HttpStatus.BAD_REQUEST,
            "INVALID_OR_EXPIRED_EMAIL_VERIFICATION_TOKEN",
            INVALID_TOKEN_MESSAGE
        );
    }

    private List<String> loadRoleNames(Long userId) {
        return userRoleRepository.findWithRoleByUserId(userId)
            .stream()
            .map(ur -> ur.getRole().getName())
            .toList();
    }

    public static String sha256Hex(String rawToken) {
        return PasswordResetService.sha256Hex(rawToken);
    }
}
