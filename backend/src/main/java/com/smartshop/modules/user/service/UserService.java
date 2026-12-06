package com.smartshop.modules.user.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.user.dto.ChangePasswordRequest;
import com.smartshop.modules.user.dto.UpdateProfileRequest;
import com.smartshop.modules.user.dto.UserResponse;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;
    private final PasswordEncoder passwordEncoder;

    public UserService(
        UserRepository userRepository,
        UserRoleRepository userRoleRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider,
        PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(Long userId) {
        User user = requireActiveUser(userId, false);
        return UserResponse.from(user, loadRoleNames(user.getId()));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = requireActiveUser(userId, true);

        String trimmedFullName = request.getFullName() == null ? "" : request.getFullName().trim();
        if (trimmedFullName.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME", "Full name must not be blank");
        }
        if (trimmedFullName.length() > 150) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_FULL_NAME", "Full name must not exceed 150 characters");
        }

        String normalizedPhone = normalizeOptionalPhone(request.getPhone());

        user.setFullName(trimmedFullName);
        user.setPhone(normalizedPhone);
        User saved = userRepository.saveAndFlush(user);

        return UserResponse.from(saved, loadRoleNames(saved.getId()));
    }

    @Transactional
    public UserResponse updateAvatar(Long userId, Long mediaId) {
        if (mediaId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_ID_REQUIRED", "Media ID is required");
        }
        User user = requireActiveUser(userId, true);

        List<MediaLink> existingLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.USER,
            userId
        );

        MediaLink alreadyLinked = existingLinks.stream()
            .filter(link -> link.getMedia().getId().equals(mediaId))
            .findFirst()
            .orElse(null);

        if (alreadyLinked != null) {
            String currentPublicUrl = storageProvider.buildPublicUrl(alreadyLinked.getMedia().getStorageKey());
            if (!currentPublicUrl.equals(user.getAvatarUrl())) {
                user.setAvatarUrl(currentPublicUrl);
                user = userRepository.saveAndFlush(user);
            }
            return UserResponse.from(user, loadRoleNames(user.getId()));
        }

        if (!existingLinks.isEmpty()) {
            List<Long> oldMediaIds = existingLinks.stream()
                .map(link -> link.getMedia().getId())
                .toList();
            mediaLinkService.detachMedia(userId, MediaEntityType.USER, userId, oldMediaIds);
        }

        List<MediaLink> attached = mediaLinkService.attachMedia(
            userId,
            MediaEntityType.USER,
            userId,
            List.of(new MediaAttachItem(mediaId, 0))
        );

        String publicUrl = storageProvider.buildPublicUrl(attached.get(0).getMedia().getStorageKey());
        user.setAvatarUrl(publicUrl);
        User saved = userRepository.saveAndFlush(user);

        return UserResponse.from(saved, loadRoleNames(saved.getId()));
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = requireActiveUser(userId, true);

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_CURRENT_PASSWORD",
                "Current password is incorrect"
            );
        }

        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "PASSWORD_CONFIRMATION_MISMATCH",
                "Password confirmation does not match"
            );
        }

        if (request.getNewPassword().equals(request.getCurrentPassword())
            || passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "PASSWORD_UNCHANGED",
                "New password must be different from current password"
            );
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        user.setTokenVersion(currentVersion + 1);
        userRepository.saveAndFlush(user);
    }

    private User requireActiveUser(Long userId, boolean lockForUpdate) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        User user = (lockForUpdate ? userRepository.lockByIdForUpdate(userId) : userRepository.findById(userId))
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        if (user.getDeletedAt() != null || user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "Account is not active");
        }
        return user;
    }

    private List<String> loadRoleNames(Long userId) {
        return userRoleRepository.findWithRoleByUserId(userId)
            .stream()
            .map(ur -> ur.getRole().getName())
            .toList();
    }

    private String normalizeOptionalPhone(String rawPhone) {
        if (rawPhone == null) {
            return null;
        }
        String trimmed = rawPhone.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 20) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Phone must not exceed 20 characters");
        }
        return trimmed;
    }
}
