package com.smartshop.modules.auth.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.auth.config.GoogleOAuthProperties;
import com.smartshop.modules.auth.dto.AuthResponse;
import com.smartshop.modules.auth.dto.GoogleAuthUrlResponse;
import com.smartshop.modules.auth.dto.GoogleCallbackRequest;
import com.smartshop.modules.auth.dto.GoogleUserInfo;
import com.smartshop.modules.user.dto.UserResponse;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.security.JwtService;
import io.jsonwebtoken.JwtException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class GoogleAuthService {

    private static final String GOOGLE_AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String DEFAULT_CUSTOMER_ROLE = "CUSTOMER";

    private final GoogleOAuthProperties properties;
    private final GoogleOAuthClient googleOAuthClient;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordEncoder passwordEncoder;

    public GoogleAuthService(
        GoogleOAuthProperties properties,
        GoogleOAuthClient googleOAuthClient,
        JwtService jwtService,
        UserRepository userRepository,
        RoleRepository roleRepository,
        UserRoleRepository userRoleRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.properties = properties;
        this.googleOAuthClient = googleOAuthClient;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public GoogleAuthUrlResponse buildAuthorizationUrl() {
        ensureConfigured();
        String nonce = UUID.randomUUID().toString();
        String state = jwtService.generateOAuthStateToken(nonce, properties.getStateTtlMs());

        String authorizationUrl = UriComponentsBuilder
            .fromUriString(GOOGLE_AUTH_ENDPOINT)
            .queryParam("client_id", properties.getClientId())
            .queryParam("redirect_uri", properties.getRedirectUri())
            .queryParam("response_type", "code")
            .queryParam("scope", "openid email profile")
            .queryParam("state", state)
            .queryParam("nonce", nonce)
            .queryParam("prompt", "select_account")
            .encode()
            .toUriString();

        return GoogleAuthUrlResponse.builder()
            .authorizationUrl(authorizationUrl)
            .state(state)
            .build();
    }

    @Transactional
    public AuthResponse authenticateWithCallback(GoogleCallbackRequest request) {
        ensureConfigured();

        String expectedNonce;
        try {
            expectedNonce = jwtService.parseAndValidateOAuthStateNonce(request.getState().trim());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BusinessException(
                HttpStatus.UNAUTHORIZED,
                "GOOGLE_OAUTH_STATE_INVALID",
                "Invalid or expired Google login session. Please try again."
            );
        }

        GoogleUserInfo googleUser = googleOAuthClient.exchangeCodeAndVerifyIdToken(
            request.getCode().trim(),
            expectedNonce
        );

        if (!googleUser.emailVerified()) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "GOOGLE_EMAIL_NOT_VERIFIED",
                "Your Google email address is not verified."
            );
        }

        String normalizedEmail = googleUser.email().trim().toLowerCase(Locale.ROOT);
        User user = resolveOrCreateGoogleUser(googleUser, normalizedEmail);

        if (user.getDeletedAt() != null || user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "Account is locked or inactive"
            );
        }

        List<String> roleNames = userRoleRepository.findWithRoleByUserId(user.getId())
            .stream()
            .map(ur -> ur.getRole().getName())
            .toList();

        int tokenVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 0;
        String accessToken = jwtService.generateToken(user.getId(), user.getEmail(), roleNames, tokenVersion);

        return AuthResponse.builder()
            .accessToken(accessToken)
            .tokenType("Bearer")
            .expiresIn(jwtService.getExpirationMs())
            .user(UserResponse.from(user, roleNames))
            .build();
    }

    private User resolveOrCreateGoogleUser(GoogleUserInfo googleUser, String normalizedEmail) {
        User bySub = userRepository.findByGoogleSub(googleUser.sub()).orElse(null);
        if (bySub != null) {
            return bySub;
        }

        User byEmail = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (byEmail != null) {
            if (byEmail.getDeletedAt() != null || byEmail.getStatus() != UserStatus.ACTIVE) {
                throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_NOT_ACTIVE",
                    "Account is locked or inactive"
                );
            }
            if (!Boolean.TRUE.equals(byEmail.getEmailVerified())) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "ACCOUNT_EMAIL_NOT_VERIFIED",
                    "An account with this email already exists and has not verified its email. Please sign in with your password and verify your email first."
                );
            }
            if (byEmail.getGoogleSub() != null && !byEmail.getGoogleSub().equals(googleUser.sub())) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "GOOGLE_ACCOUNT_MISMATCH",
                    "This email is already linked to a different Google account"
                );
            }
            // Safe account linking: only bind googleSub on already-verified accounts; never overwrite password, name, avatar, or roles
            if (byEmail.getGoogleSub() == null) {
                byEmail.setGoogleSub(googleUser.sub());
                return userRepository.saveAndFlush(byEmail);
            }
            return byEmail;
        }

        Role customerRole = roleRepository.findByName(DEFAULT_CUSTOMER_ROLE)
            .orElseThrow(() -> new ResourceNotFoundException("ROLE_NOT_FOUND", "Default CUSTOMER role not found"));

        User newUser = User.builder()
            .email(normalizedEmail)
            .passwordHash(passwordEncoder.encode(UUID.randomUUID().toString() + UUID.randomUUID()))
            .fullName(resolveDisplayName(googleUser.name(), normalizedEmail))
            .username(User.generateDefaultUsername())
            .avatarUrl(sanitizePictureUrl(googleUser.picture()))
            .status(UserStatus.ACTIVE)
            .emailVerified(Boolean.TRUE)
            .googleSub(googleUser.sub())
            .build();

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(newUser);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "GOOGLE_ACCOUNT_CONFLICT",
                "Could not create account due to concurrent registration. Please try again."
            );
        }

        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(savedUser.getId(), customerRole.getId()))
            .user(savedUser)
            .role(customerRole)
            .build());

        return savedUser;
    }

    private void ensureConfigured() {
        if (!properties.isConfigured()) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "GOOGLE_AUTH_NOT_CONFIGURED",
                "Google login is not configured on the server"
            );
        }
    }

    private String resolveDisplayName(String rawName, String email) {
        String trimmed = rawName != null ? rawName.trim() : "";
        if (!trimmed.isEmpty()) {
            return trimmed.length() > 150 ? trimmed.substring(0, 150) : trimmed;
        }
        int atIndex = email.indexOf('@');
        String fallback = atIndex > 0 ? email.substring(0, atIndex) : "SmartShop User";
        return fallback.length() > 150 ? fallback.substring(0, 150) : fallback;
    }

    private String sanitizePictureUrl(String picture) {
        if (picture == null) return null;
        String trimmed = picture.trim();
        if (trimmed.isEmpty() || trimmed.length() > 1000) return null;
        if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            return trimmed;
        }
        return null;
    }
}
