package com.smartshop.modules.auth.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.auth.config.PasswordResetProperties;
import com.smartshop.modules.auth.dto.ForgotPasswordRequest;
import com.smartshop.modules.auth.dto.ResetPasswordRequest;
import com.smartshop.modules.auth.dto.VerifyResetTokenResponse;
import com.smartshop.modules.auth.entity.PasswordResetToken;
import com.smartshop.modules.auth.repository.PasswordResetTokenRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String INVALID_TOKEN_MESSAGE = "Invalid or expired password reset token";

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordResetMailService mailService;
    private final PasswordResetProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final ReentrantLock ipRateLimitLock = new ReentrantLock();
    /**
     * Bounded per-instance in-memory IP rate-limit store (access-ordered LRU).
     * Note: This limiter is per application instance and is not a distributed rate limiter.
     */
    private final Map<String, Deque<Instant>> ipRequestHistory = new LinkedHashMap<>(256, 0.75f, true);

    public PasswordResetService(
        UserRepository userRepository,
        PasswordResetTokenRepository tokenRepository,
        PasswordResetMailService mailService,
        PasswordResetProperties properties,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.mailService = mailService;
        this.properties = properties;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request, String clientIp) {
        enforceIpRateLimit(clientIp);

        if (!mailService.isMailReady()) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "PASSWORD_RESET_UNAVAILABLE",
                "Password reset email service is currently unavailable"
            );
        }

        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        Optional<User> foundOpt = userRepository.findByEmail(normalizedEmail);
        if (foundOpt.isEmpty()) {
            return;
        }

        User user = userRepository.lockByIdForUpdate(foundOpt.get().getId()).orElse(null);
        if (user == null || user.getDeletedAt() != null || user.getStatus() != UserStatus.ACTIVE) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        if (isWithinCooldown(user.getId(), now) || isHourlyLimitExceeded(user.getId(), now)) {
            return;
        }

        tokenRepository.markAllUnusedAsUsedByUserId(user.getId(), now);

        String rawToken = generateRawToken();
        String tokenHash = sha256Hex(rawToken);
        PasswordResetToken resetToken = PasswordResetToken.builder()
            .user(user)
            .tokenHash(tokenHash)
            .expiresAt(now.plusMinutes(properties.getExpireMinutes()))
            .build();
        PasswordResetToken savedToken = tokenRepository.saveAndFlush(resetToken);

        Long tokenId = savedToken.getId();
        String targetEmail = user.getEmail();
        String targetFullName = user.getFullName();
        String resetLink = buildResetLink(rawToken);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatchAsyncResetEmail(tokenId, targetEmail, targetFullName, resetLink);
                }
            });
        } else {
            dispatchAsyncResetEmail(tokenId, targetEmail, targetFullName, resetLink);
        }
    }

    private void dispatchAsyncResetEmail(Long tokenId, String email, String fullName, String resetLink) {
        try {
            mailService.sendResetPasswordEmail(tokenId, email, fullName, resetLink);
        } catch (TaskRejectedException ex) {
            log.error("Mail executor rejected password reset email task for tokenId={}: {}", tokenId, ex.getMessage());
            mailService.invalidateFailedToken(tokenId);
        }
    }

    @Transactional(readOnly = true)
    public VerifyResetTokenResponse verifyResetToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw invalidTokenException();
        }
        String tokenHash = sha256Hex(rawToken.trim());
        PasswordResetToken token = tokenRepository.findByTokenHash(tokenHash)
            .orElseThrow(this::invalidTokenException);

        LocalDateTime now = LocalDateTime.now();
        User user = token.getUser();
        if (token.getUsedAt() != null
            || !token.getExpiresAt().isAfter(now)
            || user == null
            || user.getDeletedAt() != null
            || user.getStatus() != UserStatus.ACTIVE) {
            throw invalidTokenException();
        }
        return VerifyResetTokenResponse.builder().valid(true).build();
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String trimmedNewPassword = request.getNewPassword() == null ? "" : request.getNewPassword().trim();
        if (trimmedNewPassword.isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PASSWORD",
                "New password must not be blank"
            );
        }
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "PASSWORD_CONFIRMATION_MISMATCH",
                "Password confirmation does not match"
            );
        }

        String tokenHash = sha256Hex(request.getToken().trim());
        Long userId = tokenRepository.findUserIdByTokenHash(tokenHash)
            .orElseThrow(this::invalidTokenException);

        // Always lock User before PasswordResetToken to match requestPasswordReset lock order and avoid deadlocks.
        // Scalar userId lookup above ensures PasswordResetToken is not cached in L1 before FOR UPDATE.
        User user = userRepository.lockByIdForUpdate(userId)
            .orElseThrow(this::invalidTokenException);
        PasswordResetToken token = tokenRepository.lockByTokenHashForUpdate(tokenHash)
            .orElseThrow(this::invalidTokenException);

        LocalDateTime now = LocalDateTime.now();
        if (token.getUsedAt() != null
            || !token.getExpiresAt().isAfter(now)
            || user.getDeletedAt() != null
            || user.getStatus() != UserStatus.ACTIVE) {
            throw invalidTokenException();
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        user.setTokenVersion(currentVersion + 1);
        userRepository.saveAndFlush(user);

        token.setUsedAt(now);
        tokenRepository.saveAndFlush(token);
        tokenRepository.markAllUnusedAsUsedByUserId(user.getId(), now);
    }

    public void clearIpRateLimits() {
        ipRateLimitLock.lock();
        try {
            ipRequestHistory.clear();
        } finally {
            ipRateLimitLock.unlock();
        }
    }

    public int getTrackedIpCount() {
        ipRateLimitLock.lock();
        try {
            return ipRequestHistory.size();
        } finally {
            ipRateLimitLock.unlock();
        }
    }

    public void purgeExpiredIpEntries(Instant now) {
        Instant cutoff = now.minus(1, ChronoUnit.HOURS);
        ipRateLimitLock.lock();
        try {
            evictExpiredEntriesLocked(cutoff);
        } finally {
            ipRateLimitLock.unlock();
        }
    }

    private void enforceIpRateLimit(String clientIp) {
        int maxPerHour = properties.getIpMaxRequestsPerHour();
        if (maxPerHour <= 0) {
            return;
        }
        String key = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        Instant now = Instant.now();
        Instant cutoff = now.minus(1, ChronoUnit.HOURS);
        int maxTrackedEntries = Math.max(1, properties.getIpMaxTrackedEntries());

        ipRateLimitLock.lock();
        try {
            Deque<Instant> timestamps = ipRequestHistory.get(key);
            if (timestamps == null) {
                if (ipRequestHistory.size() >= maxTrackedEntries) {
                    evictExpiredEntriesLocked(cutoff);
                    if (ipRequestHistory.size() >= maxTrackedEntries) {
                        throw new BusinessException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "TOO_MANY_REQUESTS",
                            "Too many password reset requests. Please try again later."
                        );
                    }
                }
                timestamps = new ArrayDeque<>();
                ipRequestHistory.put(key, timestamps);
            } else {
                pruneExpiredTimestamps(timestamps, cutoff);
            }

            if (timestamps.size() >= maxPerHour) {
                throw new BusinessException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "TOO_MANY_REQUESTS",
                    "Too many password reset requests. Please try again later."
                );
            }
            timestamps.addLast(now);
        } finally {
            ipRateLimitLock.unlock();
        }
    }

    private void evictExpiredEntriesLocked(Instant cutoff) {
        Iterator<Map.Entry<String, Deque<Instant>>> it = ipRequestHistory.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Deque<Instant>> entry = it.next();
            Deque<Instant> timestamps = entry.getValue();
            pruneExpiredTimestamps(timestamps, cutoff);
            if (timestamps.isEmpty()) {
                it.remove();
            }
        }
    }

    private void pruneExpiredTimestamps(Deque<Instant> timestamps, Instant cutoff) {
        while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
            timestamps.pollFirst();
        }
    }

    private boolean isWithinCooldown(Long userId, LocalDateTime now) {
        long cooldownSeconds = properties.getCooldownSeconds();
        if (cooldownSeconds <= 0) {
            return false;
        }
        return tokenRepository.findTopByUserIdOrderByCreatedAtDescIdDesc(userId)
            .map(latest -> latest.getCreatedAt().isAfter(now.minusSeconds(cooldownSeconds)))
            .orElse(false);
    }

    private boolean isHourlyLimitExceeded(Long userId, LocalDateTime now) {
        int maxPerHour = properties.getMaxRequestsPerHour();
        if (maxPerHour <= 0) {
            return false;
        }
        return tokenRepository.countByUserIdAndCreatedAtAfter(userId, now.minusHours(1)) >= maxPerHour;
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String buildResetLink(String rawToken) {
        String baseUrl = properties.getFrontendBaseUrl() == null
            ? "http://localhost:5173"
            : properties.getFrontendBaseUrl().trim();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/reset-password?token=" + rawToken;
    }

    private BusinessException invalidTokenException() {
        return new BusinessException(
            HttpStatus.BAD_REQUEST,
            "INVALID_OR_EXPIRED_RESET_TOKEN",
            INVALID_TOKEN_MESSAGE
        );
    }

    public static String sha256Hex(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }
}
