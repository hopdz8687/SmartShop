package com.smartshop.modules.profile.service;

import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.profile.dto.PublicUserProfileResponse;
import com.smartshop.modules.profile.repository.UserFollowRepository;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final SocialPostRepository socialPostRepository;
    private final VideoRepository videoRepository;
    private final UserFollowRepository userFollowRepository;

    public ProfileService(
        UserRepository userRepository,
        SocialPostRepository socialPostRepository,
        VideoRepository videoRepository,
        UserFollowRepository userFollowRepository
    ) {
        this.userRepository = userRepository;
        this.socialPostRepository = socialPostRepository;
        this.videoRepository = videoRepository;
        this.userFollowRepository = userFollowRepository;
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
            .createdAt(target.getCreatedAt())
            .build();
    }
}
