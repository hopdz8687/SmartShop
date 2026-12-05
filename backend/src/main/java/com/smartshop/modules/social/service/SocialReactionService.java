package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.social.dto.PutSocialReactionRequest;
import com.smartshop.modules.social.dto.SocialReactionSummaryResponse;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostReaction;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.repository.SocialPostReactionRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class SocialReactionService {

    private final SocialPostRepository socialPostRepository;
    private final SocialPostReactionRepository socialPostReactionRepository;
    private final UserRepository userRepository;

    public SocialReactionService(
        SocialPostRepository socialPostRepository,
        SocialPostReactionRepository socialPostReactionRepository,
        UserRepository userRepository
    ) {
        this.socialPostRepository = socialPostRepository;
        this.socialPostReactionRepository = socialPostReactionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public SocialReactionSummaryResponse putReaction(
        Long actorUserId,
        Long postId,
        PutSocialReactionRequest request
    ) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        SocialReactionType targetType = parseReactionType(request != null ? request.getReactionType() : null);

        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .filter(p -> p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        User actor = userRepository.findById(actorUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        Optional<SocialPostReaction> existingOpt = socialPostReactionRepository.findByPostIdAndUserId(postId, actorUserId);
        if (existingOpt.isEmpty()) {
            socialPostReactionRepository.saveAndFlush(SocialPostReaction.builder()
                .post(post)
                .user(actor)
                .reactionType(targetType)
                .build());
            post.setReactionCount(post.getReactionCount() + 1);
            socialPostRepository.saveAndFlush(post);
        } else {
            SocialPostReaction existing = existingOpt.get();
            if (existing.getReactionType() != targetType) {
                existing.setReactionType(targetType);
                socialPostReactionRepository.saveAndFlush(existing);
            }
        }

        Map<SocialReactionType, Long> breakdown = buildBreakdownMap(postId);
        return SocialReactionSummaryResponse.builder()
            .postId(postId)
            .myReaction(targetType)
            .reactionCount(post.getReactionCount())
            .reactionBreakdown(breakdown)
            .build();
    }

    @Transactional
    public SocialReactionSummaryResponse deleteReaction(Long actorUserId, Long postId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }

        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .filter(p -> p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        Optional<SocialPostReaction> existingOpt = socialPostReactionRepository.findByPostIdAndUserId(postId, actorUserId);
        if (existingOpt.isPresent()) {
            socialPostReactionRepository.delete(existingOpt.get());
            socialPostReactionRepository.flush();
            post.setReactionCount(Math.max(0, post.getReactionCount() - 1));
            socialPostRepository.saveAndFlush(post);
        }

        Map<SocialReactionType, Long> breakdown = buildBreakdownMap(postId);
        return SocialReactionSummaryResponse.builder()
            .postId(postId)
            .myReaction(null)
            .reactionCount(post.getReactionCount())
            .reactionBreakdown(breakdown)
            .build();
    }

    private Map<SocialReactionType, Long> buildBreakdownMap(Long postId) {
        List<Object[]> rows = socialPostReactionRepository.countBreakdownByPostId(postId);
        Map<SocialReactionType, Long> map = new EnumMap<>(SocialReactionType.class);
        for (Object[] row : rows) {
            SocialReactionType type = (SocialReactionType) row[0];
            long count = ((Number) row[1]).longValue();
            if (count > 0) {
                map.put(type, count);
            }
        }
        return map;
    }

    public static SocialReactionType parseReactionType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_REACTION_TYPE",
                "Reaction type is required"
            );
        }
        try {
            return SocialReactionType.valueOf(rawType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_REACTION_TYPE",
                "Unsupported reaction type: " + rawType
            );
        }
    }
}
