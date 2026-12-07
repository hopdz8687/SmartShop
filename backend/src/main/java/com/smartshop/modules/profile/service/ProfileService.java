package com.smartshop.modules.profile.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.profile.dto.PublicUserProfileResponse;
import com.smartshop.modules.profile.dto.PublicUserStoreSummary;
import com.smartshop.modules.profile.dto.UserFollowListItemResponse;
import com.smartshop.modules.profile.dto.UserFollowStatusResponse;
import com.smartshop.modules.profile.repository.UserFollowRepository;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class ProfileService {

    private static final int DEFAULT_FOLLOW_LIST_SIZE = 20;
    private static final int MAX_FOLLOW_LIST_SIZE = 50;

    private final UserRepository userRepository;
    private final SocialPostRepository socialPostRepository;
    private final VideoRepository videoRepository;
    private final UserFollowRepository userFollowRepository;
    private final StoreRepository storeRepository;

    public ProfileService(
        UserRepository userRepository,
        SocialPostRepository socialPostRepository,
        VideoRepository videoRepository,
        UserFollowRepository userFollowRepository,
        StoreRepository storeRepository
    ) {
        this.userRepository = userRepository;
        this.socialPostRepository = socialPostRepository;
        this.videoRepository = videoRepository;
        this.userFollowRepository = userFollowRepository;
        this.storeRepository = storeRepository;
    }

    @Transactional(readOnly = true)
    public PublicUserProfileResponse getPublicProfile(
        Long targetUserId,
        Long viewerUserId,
        boolean viewerHasChatRole
    ) {
        User target = userRepository.findByIdAndStatusAndDeletedAtIsNull(targetUserId, UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        long postCount = socialPostRepository.countByAuthorUserIdAndStatusAndDeletedAtIsNull(
            targetUserId,
            SocialPostStatus.PUBLISHED
        );
        long videoCount = videoRepository.countByUserId(targetUserId);
        long followerCount = userFollowRepository.countByFollowingUserId(targetUserId);
        long followingCount = userFollowRepository.countByFollowerUserId(targetUserId);

        boolean isOwnProfile = viewerUserId != null && viewerUserId.equals(targetUserId);
        boolean followingByMe = viewerUserId != null
            && !isOwnProfile
            && userFollowRepository.existsByFollowerUserIdAndFollowingUserId(viewerUserId, targetUserId);
        boolean canMessage = viewerUserId != null && viewerHasChatRole && !isOwnProfile;

        PublicUserStoreSummary activeStore = storeRepository.findByUserId(targetUserId)
            .filter(store -> store.getDeletedAt() == null && store.getStatus() == StoreStatus.ACTIVE)
            .map(PublicUserStoreSummary::from)
            .orElse(null);

        return PublicUserProfileResponse.builder()
            .id(target.getId())
            .fullName(target.getFullName())
            .username(target.getUsername())
            .avatarUrl(target.getAvatarUrl())
            .bio(target.getBio())
            .postCount(postCount)
            .videoCount(videoCount)
            .followerCount(followerCount)
            .followingCount(followingCount)
            .followingByMe(followingByMe)
            .isOwnProfile(isOwnProfile)
            .canMessage(canMessage)
            .store(activeStore)
            .createdAt(target.getCreatedAt())
            .build();
    }

    @Transactional
    public UserFollowStatusResponse followUser(Long actorUserId, Long targetUserId) {
        validateFollowParticipants(actorUserId, targetUserId);
        userFollowRepository.insertIgnore(actorUserId, targetUserId);
        long followerCount = userFollowRepository.countByFollowingUserId(targetUserId);
        return UserFollowStatusResponse.builder()
            .targetUserId(targetUserId)
            .followingByMe(true)
            .followerCount(followerCount)
            .build();
    }

    @Transactional
    public UserFollowStatusResponse unfollowUser(Long actorUserId, Long targetUserId) {
        validateFollowParticipants(actorUserId, targetUserId);
        userFollowRepository.deleteByFollowerUserIdAndFollowingUserId(actorUserId, targetUserId);
        long followerCount = userFollowRepository.countByFollowingUserId(targetUserId);
        return UserFollowStatusResponse.builder()
            .targetUserId(targetUserId)
            .followingByMe(false)
            .followerCount(followerCount)
            .build();
    }

    @Transactional(readOnly = true)
    public Page<UserFollowListItemResponse> getFollowers(
        Long targetUserId,
        Long viewerUserId,
        Integer page,
        Integer size
    ) {
        return loadFollowList(targetUserId, viewerUserId, page, size, true);
    }

    @Transactional(readOnly = true)
    public Page<UserFollowListItemResponse> getFollowing(
        Long targetUserId,
        Long viewerUserId,
        Integer page,
        Integer size
    ) {
        return loadFollowList(targetUserId, viewerUserId, page, size, false);
    }

    private Page<UserFollowListItemResponse> loadFollowList(
        Long targetUserId,
        Long viewerUserId,
        Integer page,
        Integer size,
        boolean followers
    ) {
        userRepository.findByIdAndStatusAndDeletedAtIsNull(targetUserId, UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        int effectivePage = page == null ? 0 : page;
        if (effectivePage < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        int effectiveSize = size == null ? DEFAULT_FOLLOW_LIST_SIZE : size;
        if (effectiveSize <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SIZE", "Page size must be > 0");
        }
        effectiveSize = Math.min(effectiveSize, MAX_FOLLOW_LIST_SIZE);

        Pageable pageable = PageRequest.of(effectivePage, effectiveSize);
        Page<User> userPage = followers
            ? userFollowRepository.findActiveFollowers(targetUserId, UserStatus.ACTIVE, pageable)
            : userFollowRepository.findActiveFollowing(targetUserId, UserStatus.ACTIVE, pageable);

        List<User> users = userPage.getContent();
        Set<Long> viewerFollowingIds = Set.of();
        if (viewerUserId != null && !users.isEmpty()) {
            List<Long> targetIds = users.stream().map(User::getId).toList();
            viewerFollowingIds = new HashSet<>(
                userFollowRepository.findFollowingUserIdsIn(viewerUserId, targetIds)
            );
        }

        Set<Long> finalViewerFollowingIds = viewerFollowingIds;
        List<UserFollowListItemResponse> items = users.stream()
            .map(u -> {
                boolean isSelf = viewerUserId != null && viewerUserId.equals(u.getId());
                boolean followingByMe = viewerUserId != null && !isSelf && finalViewerFollowingIds.contains(u.getId());
                return UserFollowListItemResponse.builder()
                    .id(u.getId())
                    .fullName(u.getFullName())
                    .username(u.getUsername())
                    .avatarUrl(u.getAvatarUrl())
                    .followingByMe(followingByMe)
                    .isOwnProfile(isSelf)
                    .build();
            })
            .toList();

        return new PageImpl<>(items, pageable, userPage.getTotalElements());
    }

    private void validateFollowParticipants(Long actorUserId, Long targetUserId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        userRepository.findByIdAndStatusAndDeletedAtIsNull(actorUserId, UserStatus.ACTIVE)
            .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "Account is not active"));
        userRepository.findByIdAndStatusAndDeletedAtIsNull(targetUserId, UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
        if (actorUserId.equals(targetUserId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "CANNOT_FOLLOW_SELF", "You cannot follow yourself");
        }
    }
}
