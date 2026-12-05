package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.social.dto.PutSocialReactionRequest;
import com.smartshop.modules.social.dto.SocialCommentReactionSummaryResponse;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentReaction;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.repository.SocialCommentReactionRepository;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class SocialCommentReactionService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final SocialCommentRepository socialCommentRepository;
    private final SocialPostRepository socialPostRepository;
    private final SocialCommentReactionRepository socialCommentReactionRepository;
    private final UserRepository userRepository;

    public SocialCommentReactionService(
        SocialCommentRepository socialCommentRepository,
        SocialPostRepository socialPostRepository,
        SocialCommentReactionRepository socialCommentReactionRepository,
        UserRepository userRepository
    ) {
        this.socialCommentRepository = socialCommentRepository;
        this.socialPostRepository = socialPostRepository;
        this.socialCommentReactionRepository = socialCommentReactionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public SocialCommentReactionSummaryResponse putReaction(
        Long actorUserId,
        Long commentId,
        PutSocialReactionRequest request
    ) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        SocialReactionType targetType = SocialReactionService.parseReactionType(
            request != null ? request.getReactionType() : null
        );
        lockInteractableComment(commentId);
        requireActiveUser(actorUserId);

        socialCommentReactionRepository.upsertReaction(
            commentId,
            actorUserId,
            targetType.name(),
            LocalDateTime.now(APP_ZONE)
        );

        return buildSummaryResponse(commentId, targetType);
    }

    @Transactional
    public SocialCommentReactionSummaryResponse deleteReaction(Long actorUserId, Long commentId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        lockInteractableComment(commentId);
        requireActiveUser(actorUserId);

        Optional<SocialCommentReaction> existingOpt = socialCommentReactionRepository.findByCommentIdAndUserId(
            commentId,
            actorUserId
        );
        if (existingOpt.isPresent()) {
            socialCommentReactionRepository.delete(existingOpt.get());
            socialCommentReactionRepository.flush();
        }

        return buildSummaryResponse(commentId, null);
    }

    private User requireActiveUser(Long actorUserId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        return userRepository.findById(actorUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
    }

    private SocialComment lockInteractableComment(Long commentId) {
        SocialComment comment = socialCommentRepository.lockByIdForUpdate(commentId)
            .filter(c -> c.getStatus() == SocialCommentStatus.VISIBLE && c.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

        SocialPost post = socialPostRepository.findById(comment.getPost().getId())
            .filter(p -> p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        return comment;
    }

    private SocialCommentReactionSummaryResponse buildSummaryResponse(Long commentId, SocialReactionType myReaction) {
        List<Object[]> rows = socialCommentReactionRepository.countBreakdownByCommentId(commentId);
        Map<SocialReactionType, Long> breakdown = new EnumMap<>(SocialReactionType.class);
        long total = 0L;
        for (Object[] row : rows) {
            SocialReactionType type = (SocialReactionType) row[0];
            long count = ((Number) row[1]).longValue();
            if (count > 0) {
                breakdown.put(type, count);
                total += count;
            }
        }
        return SocialCommentReactionSummaryResponse.builder()
            .commentId(commentId)
            .myReaction(myReaction)
            .reactionCount(total)
            .reactionBreakdown(breakdown)
            .build();
    }
}
