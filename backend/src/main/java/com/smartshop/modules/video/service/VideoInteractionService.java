package com.smartshop.modules.video.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.dto.CreateVideoCommentRequest;
import com.smartshop.modules.video.dto.VideoCommentLikeResponse;
import com.smartshop.modules.video.dto.VideoCommentResponse;
import com.smartshop.modules.video.dto.VideoLikeResponse;
import com.smartshop.modules.video.dto.VideoPublisherSummary;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.entity.VideoComment;
import com.smartshop.modules.video.repository.VideoCommentLikeRepository;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoLikeRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
public class VideoInteractionService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final int DEFAULT_COMMENT_SIZE = 20;
    private static final int MAX_COMMENT_SIZE = 50;
    private static final int MAX_COMMENT_LENGTH = 1000;

    private final VideoRepository videoRepository;
    private final VideoLikeRepository videoLikeRepository;
    private final VideoCommentRepository videoCommentRepository;
    private final VideoCommentLikeRepository videoCommentLikeRepository;
    private final MediaLinkService mediaLinkService;
    private final UserRepository userRepository;

    public VideoInteractionService(
        VideoRepository videoRepository,
        VideoLikeRepository videoLikeRepository,
        VideoCommentRepository videoCommentRepository,
        VideoCommentLikeRepository videoCommentLikeRepository,
        MediaLinkService mediaLinkService,
        UserRepository userRepository
    ) {
        this.videoRepository = videoRepository;
        this.videoLikeRepository = videoLikeRepository;
        this.videoCommentRepository = videoCommentRepository;
        this.videoCommentLikeRepository = videoCommentLikeRepository;
        this.mediaLinkService = mediaLinkService;
        this.userRepository = userRepository;
    }

    @Transactional
    public VideoLikeResponse likeVideo(Long userId, Long videoId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));
        requireActiveUser(userId);

        videoLikeRepository.insertIgnore(videoId, userId, LocalDateTime.now(APP_ZONE));

        long likeCount = videoLikeRepository.countByVideoId(videoId);
        return VideoLikeResponse.builder()
            .videoId(videoId)
            .likedByMe(true)
            .likeCount(likeCount)
            .build();
    }

    @Transactional
    public VideoLikeResponse unlikeVideo(Long userId, Long videoId) {
        requireActiveUser(userId);
        videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        videoLikeRepository.deleteByVideoIdAndUserId(videoId, userId);

        long likeCount = videoLikeRepository.countByVideoId(videoId);
        return VideoLikeResponse.builder()
            .videoId(videoId)
            .likedByMe(false)
            .likeCount(likeCount)
            .build();
    }

    @Transactional(readOnly = true)
    public Page<VideoCommentResponse> getComments(Long videoId, Integer page, Integer size) {
        if (!videoRepository.existsById(videoId)) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        int effectivePage = page == null ? 0 : page;
        if (effectivePage < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        int effectiveSize = size == null ? DEFAULT_COMMENT_SIZE : size;
        if (effectiveSize <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SIZE", "Page size must be > 0");
        }
        Pageable pageable = PageRequest.of(effectivePage, Math.min(effectiveSize, MAX_COMMENT_SIZE));

        return videoCommentRepository.findByVideoIdOrderByCreatedAtAscIdAsc(videoId, pageable)
            .map(this::toCommentResponse);
    }

    @Transactional
    public VideoCommentResponse createComment(Long userId, Long videoId, CreateVideoCommentRequest request) {
        User author = requireActiveUser(userId);
        Video video = videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        String content = request.getContent() == null ? "" : request.getContent().trim();
        if (content.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VIDEO_COMMENT_EMPTY", "Comment content must not be blank");
        }
        if (content.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "VIDEO_COMMENT_TOO_LONG",
                "Comment content must not exceed " + MAX_COMMENT_LENGTH + " characters"
            );
        }

        VideoComment saved = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content(content)
            .build());

        return toCommentResponse(saved);
    }

    @Transactional
    public void deleteComment(Long userId, Long videoId, Long commentId) {
        requireActiveUser(userId);

        VideoComment comment = videoCommentRepository.lockByIdForUpdate(commentId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found"));

        if (!comment.getVideo().getId().equals(videoId)) {
            throw new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found");
        }
        if (!comment.getUser().getId().equals(userId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to delete this comment"
            );
        }

        List<Long> replyIds = List.of();
        List<Long> commentIdsToDelete = new ArrayList<>();
        if (comment.getParentCommentId() == null) {
            List<VideoComment> lockedReplies = videoCommentRepository.lockByParentCommentIdOrderByIdAsc(commentId);
            if (!lockedReplies.isEmpty()) {
                replyIds = lockedReplies.stream().map(VideoComment::getId).toList();
                commentIdsToDelete.addAll(replyIds);
            }
        }
        commentIdsToDelete.add(commentId);

        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIdsToDelete);
        videoCommentLikeRepository.deleteByCommentIdIn(commentIdsToDelete);
        if (!replyIds.isEmpty()) {
            videoCommentRepository.deleteByIdIn(replyIds);
        }
        videoCommentRepository.delete(comment);
        videoCommentRepository.flush();
    }

    @Transactional
    public VideoCommentLikeResponse likeComment(Long userId, Long videoId, Long commentId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        lockCommentForVideo(videoId, commentId);
        requireActiveUser(userId);

        videoCommentLikeRepository.insertIgnore(commentId, userId, LocalDateTime.now(APP_ZONE));

        long likeCount = videoCommentLikeRepository.countByCommentId(commentId);
        return VideoCommentLikeResponse.builder()
            .commentId(commentId)
            .likedByMe(true)
            .likeCount(likeCount)
            .build();
    }

    @Transactional
    public VideoCommentLikeResponse unlikeComment(Long userId, Long videoId, Long commentId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        lockCommentForVideo(videoId, commentId);
        requireActiveUser(userId);

        videoCommentLikeRepository.deleteByCommentIdAndUserId(commentId, userId);

        long likeCount = videoCommentLikeRepository.countByCommentId(commentId);
        return VideoCommentLikeResponse.builder()
            .commentId(commentId)
            .likedByMe(false)
            .likeCount(likeCount)
            .build();
    }

    private VideoComment lockCommentForVideo(Long videoId, Long commentId) {
        VideoComment comment = videoCommentRepository.lockByIdForUpdate(commentId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found"));
        if (!comment.getVideo().getId().equals(videoId)) {
            throw new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found");
        }
        return comment;
    }

    private User requireActiveUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        return userRepository.findById(userId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
    }

    private VideoCommentResponse toCommentResponse(VideoComment comment) {
        User author = comment.getUser();
        return VideoCommentResponse.builder()
            .id(comment.getId())
            .videoId(comment.getVideo().getId())
            .author(VideoPublisherSummary.builder()
                .id(author.getId())
                .fullName(author.getFullName())
                .avatarUrl(author.getAvatarUrl())
                .build())
            .content(comment.getContent())
            .createdAt(comment.getCreatedAt())
            .build();
    }
}
