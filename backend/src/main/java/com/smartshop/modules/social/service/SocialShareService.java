package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.social.dto.CreateSocialShareRequest;
import com.smartshop.modules.social.dto.SocialShareResponse;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostShare;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.social.repository.SocialPostShareRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class SocialShareService {

    private static final String DEFAULT_CHANNEL = "INTERNAL_LINK";

    private final SocialPostRepository socialPostRepository;
    private final SocialPostShareRepository socialPostShareRepository;
    private final UserRepository userRepository;

    public SocialShareService(
        SocialPostRepository socialPostRepository,
        SocialPostShareRepository socialPostShareRepository,
        UserRepository userRepository
    ) {
        this.socialPostRepository = socialPostRepository;
        this.socialPostShareRepository = socialPostShareRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public SocialShareResponse sharePost(
        Long actorUserId,
        Long postId,
        CreateSocialShareRequest request
    ) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }

        String channel = resolveShareChannel(request != null ? request.getChannel() : null);

        // Lock social_posts FOR UPDATE before inserting into social_post_shares and updating share_count.
        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .filter(p -> p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        User actor = userRepository.findById(actorUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        socialPostShareRepository.saveAndFlush(SocialPostShare.builder()
            .post(post)
            .user(actor)
            .shareChannel(channel)
            .build());

        int nextShareCount = post.getShareCount() + 1;
        post.setShareCount(nextShareCount);
        socialPostRepository.saveAndFlush(post);

        return SocialShareResponse.builder()
            .postId(postId)
            .shareCount(nextShareCount)
            .sharePath("/feed/posts/" + postId)
            .build();
    }

    private String resolveShareChannel(String rawChannel) {
        if (rawChannel == null) {
            return DEFAULT_CHANNEL;
        }
        String normalized = rawChannel.trim().toUpperCase(Locale.ROOT);
        if (!DEFAULT_CHANNEL.equals(normalized)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_SHARE_CHANNEL",
                "Only INTERNAL_LINK share channel is supported"
            );
        }
        return DEFAULT_CHANNEL;
    }
}
