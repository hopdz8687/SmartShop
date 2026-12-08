package com.smartshop.modules.user.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.DuplicateResourceException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.user.dto.AdminResetPasswordRequest;
import com.smartshop.modules.user.dto.AdminUpdateUserRequest;
import com.smartshop.modules.user.dto.AdminUserResponse;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AdminUserService {

    private static final String ANON_EMAIL_DOMAIN = "deleted.smartshop.invalid";

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final MediaLinkService mediaLinkService;

    public AdminUserService(
        UserRepository userRepository,
        UserRoleRepository userRoleRepository,
        RoleRepository roleRepository,
        PasswordEncoder passwordEncoder,
        MediaLinkService mediaLinkService
    ) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.mediaLinkService = mediaLinkService;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> getUsers(
        String keyword,
        String role,
        UserStatus status,
        boolean includeDeleted,
        boolean deletedOnly,
        Pageable pageable
    ) {
        String normalizedKeyword = trimToNull(keyword);
        Long idKeyword = parsePositiveLongOrNull(normalizedKeyword);
        String normalizedRole = normalizeRoleFilter(role);

        Page<User> userPage = userRepository.searchForAdmin(
            normalizedKeyword,
            idKeyword,
            normalizedRole,
            status,
            includeDeleted,
            deletedOnly,
            pageable
        );

        if (userPage.isEmpty()) {
            return userPage.map(u -> AdminUserResponse.from(u, List.of()));
        }

        List<Long> userIds = userPage.getContent().stream().map(User::getId).toList();
        Map<Long, List<String>> rolesByUserId = loadRolesMap(userIds);

        return userPage.map(user ->
            AdminUserResponse.from(user, rolesByUserId.getOrDefault(user.getId(), List.of()))
        );
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getUserDetail(Long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
        return AdminUserResponse.from(user, loadRoleNames(user.getId()));
    }

    @Transactional
    public AdminUserResponse updateUser(Long targetUserId, AdminUpdateUserRequest request) {
        User user = lockUserOrThrow(targetUserId);
        ensureNotSoftDeleted(user);

        String trimmedFullName = request.getFullName() == null ? "" : request.getFullName().trim();
        if (trimmedFullName.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME", "Full name must not be blank");
        }
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (!normalizedEmail.equals(user.getEmail())
            && userRepository.existsByEmailAndIdNot(normalizedEmail, targetUserId)) {
            throw new DuplicateResourceException("EMAIL_ALREADY_EXISTS", "Email is already registered");
        }

        user.setFullName(trimmedFullName);
        user.setEmail(normalizedEmail);

        User saved;
        try {
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("EMAIL_ALREADY_EXISTS", "Email is already registered");
        }

        return AdminUserResponse.from(saved, loadRoleNames(saved.getId()));
    }

    @Transactional
    public void resetPassword(Long targetUserId, AdminResetPasswordRequest request) {
        User user = lockUserOrThrow(targetUserId);
        ensureNotSoftDeleted(user);

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "PASSWORD_CONFIRMATION_MISMATCH",
                "Password confirmation does not match"
            );
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        incrementTokenVersion(user);
        userRepository.saveAndFlush(user);
    }

    @Transactional
    public AdminUserResponse lockUser(Long actorUserId, Long targetUserId) {
        if (actorUserId != null && actorUserId.equals(targetUserId)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_LOCK_SELF",
                "Admin cannot lock their own account"
            );
        }

        User user = lockUserOrThrow(targetUserId);
        ensureNotSoftDeleted(user);

        if (user.getStatus() == UserStatus.LOCKED) {
            return AdminUserResponse.from(user, loadRoleNames(user.getId()));
        }

        ensureNotLastActiveAdmin(
            targetUserId,
            "CANNOT_LOCK_LAST_ADMIN",
            "Cannot lock the last active admin account"
        );

        user.setStatus(UserStatus.LOCKED);
        incrementTokenVersion(user);
        User saved = userRepository.saveAndFlush(user);
        return AdminUserResponse.from(saved, loadRoleNames(saved.getId()));
    }

    @Transactional
    public AdminUserResponse unlockUser(Long targetUserId) {
        User user = lockUserOrThrow(targetUserId);
        ensureNotSoftDeleted(user);

        if (user.getStatus() == UserStatus.ACTIVE) {
            return AdminUserResponse.from(user, loadRoleNames(user.getId()));
        }
        if (user.getStatus() != UserStatus.LOCKED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "USER_NOT_LOCKED",
                "Only locked accounts can be unlocked"
            );
        }

        user.setStatus(UserStatus.ACTIVE);
        User saved = userRepository.saveAndFlush(user);
        return AdminUserResponse.from(saved, loadRoleNames(saved.getId()));
    }

    @Transactional
    public AdminUserResponse softDeleteUser(Long actorUserId, Long targetUserId) {
        if (actorUserId != null && actorUserId.equals(targetUserId)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CANNOT_DELETE_SELF",
                "Admin cannot delete their own account"
            );
        }

        User user = lockUserOrThrow(targetUserId);
        if (user.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "USER_ALREADY_DELETED",
                "User account is already deleted"
            );
        }

        ensureNotLastActiveAdmin(
            targetUserId,
            "CANNOT_DELETE_LAST_ADMIN",
            "Cannot delete the last active admin account"
        );

        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(user.getId()));
        user.setAvatarUrl(null);
        user.setEmail(buildAnonymizedEmail(user.getId()));
        user.setStatus(UserStatus.INACTIVE);
        user.setDeletedAt(LocalDateTime.now());
        incrementTokenVersion(user);

        User saved = userRepository.saveAndFlush(user);
        return AdminUserResponse.from(saved, loadRoleNames(saved.getId()));
    }

    private User lockUserOrThrow(Long userId) {
        return userRepository.lockByIdForUpdate(userId)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
    }

    private void ensureNotSoftDeleted(User user) {
        if (user.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "USER_ALREADY_DELETED",
                "Cannot perform this operation on a deleted user"
            );
        }
    }

    private void ensureNotLastActiveAdmin(Long targetUserId, String errorCode, String message) {
        List<Long> activeAdminIds = userRepository.lockActiveAdminIds();
        if (activeAdminIds.contains(targetUserId) && activeAdminIds.size() <= 1) {
            throw new BusinessException(HttpStatus.CONFLICT, errorCode, message);
        }
    }

    private void incrementTokenVersion(User user) {
        int current = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        user.setTokenVersion(current + 1);
    }

    private String buildAnonymizedEmail(Long userId) {
        String randomToken = UUID.randomUUID().toString().replace("-", "");
        return "deleted." + userId + "." + randomToken + "@" + ANON_EMAIL_DOMAIN;
    }

    private String normalizeRoleFilter(String role) {
        String trimmed = trimToNull(role);
        if (trimmed == null) {
            return null;
        }
        String upper = trimmed.toUpperCase(Locale.ROOT);
        if (!roleRepository.existsByName(upper)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_ROLE_FILTER",
                "Unsupported role filter: " + role
            );
        }
        return upper;
    }

    private Long parsePositiveLongOrNull(String value) {
        if (value == null || !value.matches("\\d+")) {
            return null;
        }
        try {
            long parsed = Long.parseLong(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private List<String> loadRoleNames(Long userId) {
        return userRoleRepository.findWithRoleByUserId(userId)
            .stream()
            .map(ur -> ur.getRole().getName())
            .toList();
    }

    private Map<Long, List<String>> loadRolesMap(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return userRoleRepository.findWithRoleByUserIdIn(userIds)
            .stream()
            .collect(Collectors.groupingBy(
                ur -> ur.getUser().getId(),
                Collectors.mapping(ur -> ur.getRole().getName(), Collectors.toList())
            ));
    }
}
