package com.smartshop.modules.video.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.dto.CreateVideoCommentRequest;
import com.smartshop.modules.video.dto.VideoCommentLikeResponse;
import com.smartshop.modules.video.dto.VideoCommentMediaSummary;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class VideoInteractionService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final int DEFAULT_COMMENT_SIZE = 20;
    private static final int MAX_COMMENT_SIZE = 50;
    private static final int DEFAULT_REPLY_LIMIT = 2;
    private static final int MAX_REPLY_LIMIT = 5;
    private static final int DEFAULT_REPLY_SIZE = 10;
    private static final int MAX_COMMENT_LENGTH = 1000;

    private final VideoRepository videoRepository;
    private final VideoLikeRepository videoLikeRepository;
    private final VideoCommentRepository videoCommentRepository;
    private final VideoCommentLikeRepository videoCommentLikeRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;
    private final UserRepository userRepository;

    public VideoInteractionService(
        VideoRepository videoRepository,
        VideoLikeRepository videoLikeRepository,
        VideoCommentRepository videoCommentRepository,
        VideoCommentLikeRepository videoCommentLikeRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider,
        UserRepository userRepository
    ) {
        this.videoRepository = videoRepository;
        this.videoLikeRepository = videoLikeRepository;
        this.videoCommentRepository = videoCommentRepository;
        this.videoCommentLikeRepository = videoCommentLikeRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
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
        return getComments(videoId, null, page, size, DEFAULT_REPLY_LIMIT);
    }

    @Transactional(readOnly = true)
    public Page<VideoCommentResponse> getComments(
        Long videoId,
        Long viewerUserId,
        Integer page,
        Integer size,
        Integer replyLimit
    ) {
        if (!videoRepository.existsById(videoId)) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        Pageable pageable = buildCommentPageable(page, size, DEFAULT_COMMENT_SIZE);
        int effectiveReplyLimit = resolveReplyLimit(replyLimit);

        Page<VideoComment> rootPage = videoCommentRepository.findByVideoIdAndParentCommentIdIsNullOrderByCreatedAtAscIdAsc(
            videoId,
            pageable
        );
        List<VideoComment> roots = rootPage.getContent();
        if (roots.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, rootPage.getTotalElements());
        }

        List<Long> rootIds = roots.stream().map(VideoComment::getId).toList();
        Map<Long, Long> replyCountMap = toCountMap(videoCommentRepository.countDirectRepliesByParentIds(rootIds));

        Map<Long, List<VideoComment>> previewRepliesByRoot = new HashMap<>();
        List<VideoComment> allPreviewReplies = new ArrayList<>();
        if (effectiveReplyLimit > 0) {
            List<VideoComment> rawPreviews = videoCommentRepository.findPreviewRepliesForRoots(rootIds, effectiveReplyLimit);
            if (!rawPreviews.isEmpty()) {
                List<Long> previewIds = rawPreviews.stream().map(VideoComment::getId).toList();
                Map<Long, VideoComment> hydratedUsersById = new HashMap<>();
                for (VideoComment vc : videoCommentRepository.findAllWithUserByIdIn(previewIds)) {
                    hydratedUsersById.put(vc.getId(), vc);
                }
                for (VideoComment raw : rawPreviews) {
                    VideoComment withUser = hydratedUsersById.getOrDefault(raw.getId(), raw);
                    allPreviewReplies.add(withUser);
                    previewRepliesByRoot.computeIfAbsent(withUser.getParentCommentId(), ignored -> new ArrayList<>())
                        .add(withUser);
                }
            }
        }

        List<VideoComment> allCommentsToHydrate = new ArrayList<>(roots.size() + allPreviewReplies.size());
        allCommentsToHydrate.addAll(roots);
        allCommentsToHydrate.addAll(allPreviewReplies);
        CommentHydrationContext ctx = loadHydrationContext(allCommentsToHydrate, viewerUserId);

        List<VideoCommentResponse> content = roots.stream().map(root -> {
            List<VideoComment> previews = previewRepliesByRoot.getOrDefault(root.getId(), List.of());
            List<VideoCommentResponse> previewResponses = previews.stream()
                .map(reply -> toHydratedResponse(reply, 0L, List.of(), ctx))
                .toList();
            long replyCount = replyCountMap.getOrDefault(root.getId(), 0L);
            return toHydratedResponse(root, replyCount, previewResponses, ctx);
        }).toList();

        return new PageImpl<>(content, pageable, rootPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Page<VideoCommentResponse> getReplies(
        Long videoId,
        Long commentId,
        Long viewerUserId,
        Integer page,
        Integer size
    ) {
        if (!videoRepository.existsById(videoId)) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        VideoComment parent = videoCommentRepository.findById(commentId)
            .filter(c -> c.getVideo().getId().equals(videoId))
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found"));
        if (parent.getParentCommentId() != null || parent.getDepth() > 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "VIDEO_COMMENT_NOT_ROOT",
                "Replies can only be listed for a root comment"
            );
        }

        Pageable pageable = buildCommentPageable(page, size, DEFAULT_REPLY_SIZE);
        Page<VideoComment> replyPage = videoCommentRepository.findByParentCommentIdOrderByCreatedAtAscIdAsc(
            commentId,
            pageable
        );
        List<VideoComment> replies = replyPage.getContent();
        if (replies.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, replyPage.getTotalElements());
        }

        CommentHydrationContext ctx = loadHydrationContext(replies, viewerUserId);
        List<VideoCommentResponse> content = replies.stream()
            .map(reply -> toHydratedResponse(reply, 0L, List.of(), ctx))
            .toList();
        return new PageImpl<>(content, pageable, replyPage.getTotalElements());
    }

    @Transactional
    public VideoCommentResponse createComment(Long userId, Long videoId, CreateVideoCommentRequest request) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        Video video = videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));
        User author = requireActiveUser(userId);

        String content = request != null && request.getContent() != null ? request.getContent().trim() : "";
        Long mediaId = request != null ? request.getMediaId() : null;
        if (content.isEmpty() && mediaId == null) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "VIDEO_COMMENT_EMPTY",
                "Comment content or media must not be blank"
            );
        }
        if (content.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "VIDEO_COMMENT_TOO_LONG",
                "Comment content must not exceed " + MAX_COMMENT_LENGTH + " characters"
            );
        }

        Long parentCommentId = request != null ? request.getParentCommentId() : null;
        int depth = 0;
        if (parentCommentId != null) {
            VideoComment parent = videoCommentRepository.lockByIdForUpdate(parentCommentId)
                .filter(c -> c.getVideo().getId().equals(videoId))
                .orElseThrow(() -> new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Parent comment not found"));
            if (parent.getParentCommentId() != null || parent.getDepth() > 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VIDEO_COMMENT_REPLY_DEPTH_EXCEEDED",
                    "Replies are only supported one level deep"
                );
            }
            depth = 1;
        }

        VideoComment saved = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .parentCommentId(parentCommentId)
            .depth(depth)
            .content(content)
            .build());

        if (mediaId != null) {
            mediaLinkService.attachMedia(
                userId,
                MediaEntityType.VIDEO_COMMENT,
                saved.getId(),
                List.of(new MediaAttachItem(mediaId, 0))
            );
        }

        CommentHydrationContext ctx = loadHydrationContext(List.of(saved), userId);
        return toHydratedResponse(saved, 0L, List.of(), ctx);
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

    private Pageable buildCommentPageable(Integer page, Integer size, int defaultSize) {
        int effectivePage = page == null ? 0 : page;
        if (effectivePage < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        int effectiveSize = size == null ? defaultSize : size;
        if (effectiveSize <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SIZE", "Page size must be > 0");
        }
        return PageRequest.of(effectivePage, Math.min(effectiveSize, MAX_COMMENT_SIZE));
    }

    private int resolveReplyLimit(Integer replyLimit) {
        int effective = replyLimit == null ? DEFAULT_REPLY_LIMIT : replyLimit;
        if (effective < 0) {
            return 0;
        }
        return Math.min(effective, MAX_REPLY_LIMIT);
    }

    private CommentHydrationContext loadHydrationContext(List<VideoComment> comments, Long viewerUserId) {
        if (comments.isEmpty()) {
            return new CommentHydrationContext(Map.of(), Set.of(), Map.of());
        }
        List<Long> commentIds = comments.stream().map(VideoComment::getId).toList();
        Map<Long, Long> likeCounts = toCountMap(videoCommentLikeRepository.countByCommentIdIn(commentIds));
        Set<Long> likedCommentIds = viewerUserId == null
            ? Set.of()
            : new HashSet<>(videoCommentLikeRepository.findLikedCommentIdsByUserIdAndCommentIdIn(viewerUserId, commentIds));
        Map<Long, VideoCommentMediaSummary> mediaByCommentId = loadCommentMedia(commentIds);
        return new CommentHydrationContext(likeCounts, likedCommentIds, mediaByCommentId);
    }

    private Map<Long, VideoCommentMediaSummary> loadCommentMedia(List<Long> commentIds) {
        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            MediaEntityType.VIDEO_COMMENT,
            commentIds,
            MediaVisibility.PUBLIC,
            MediaPurpose.VIDEO_COMMENT,
            MediaStatus.ATTACHED
        );
        Map<Long, VideoCommentMediaSummary> result = new HashMap<>();
        for (MediaLink link : links) {
            result.computeIfAbsent(link.getEntityId(), ignored -> VideoCommentMediaSummary.builder()
                .mediaId(link.getMedia().getId())
                .mediaType(link.getMedia().getMediaType())
                .mimeType(link.getMedia().getMimeType())
                .url(storageProvider.buildPublicUrl(link.getMedia().getStorageKey()))
                .sizeBytes(link.getMedia().getSizeBytes())
                .build());
        }
        return result;
    }

    private Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            Long id = ((Number) row[0]).longValue();
            Long count = ((Number) row[1]).longValue();
            map.put(id, count);
        }
        return map;
    }

    private VideoCommentResponse toHydratedResponse(
        VideoComment comment,
        long replyCount,
        List<VideoCommentResponse> previewReplies,
        CommentHydrationContext ctx
    ) {
        User author = comment.getUser();
        return VideoCommentResponse.builder()
            .id(comment.getId())
            .videoId(comment.getVideo().getId())
            .parentCommentId(comment.getParentCommentId())
            .depth(comment.getDepth())
            .author(VideoPublisherSummary.builder()
                .id(author.getId())
                .fullName(author.getFullName())
                .avatarUrl(author.getAvatarUrl())
                .build())
            .content(comment.getContent())
            .likeCount(ctx.likeCounts().getOrDefault(comment.getId(), 0L))
            .likedByMe(ctx.likedCommentIds().contains(comment.getId()))
            .replyCount(replyCount)
            .hasMoreReplies(replyCount > previewReplies.size())
            .media(ctx.mediaByCommentId().get(comment.getId()))
            .replies(previewReplies)
            .createdAt(comment.getCreatedAt())
            .build();
    }

    private record CommentHydrationContext(
        Map<Long, Long> likeCounts,
        Set<Long> likedCommentIds,
        Map<Long, VideoCommentMediaSummary> mediaByCommentId
    ) {
    }
}
