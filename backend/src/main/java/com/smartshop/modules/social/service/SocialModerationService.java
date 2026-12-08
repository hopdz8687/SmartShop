package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.social.dto.AdminSocialPostPriorityResponse;
import com.smartshop.modules.social.dto.AdminSocialReportResponse;
import com.smartshop.modules.social.dto.CreateSocialReportRequest;
import com.smartshop.modules.social.dto.HandleSocialReportRequest;
import com.smartshop.modules.social.dto.ModerateSocialTargetRequest;
import com.smartshop.modules.social.dto.SocialDirectModerationAction;
import com.smartshop.modules.social.dto.SocialModerationLogResponse;
import com.smartshop.modules.social.dto.SocialReportHandleAction;
import com.smartshop.modules.social.dto.SocialReportResponse;
import com.smartshop.modules.social.dto.SocialReportTargetPreview;
import com.smartshop.modules.social.dto.UpdateSocialPostPinRequest;
import com.smartshop.modules.social.dto.UpdateSocialPostPriorityRequest;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialModerationAction;
import com.smartshop.modules.social.entity.SocialModerationLog;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReport;
import com.smartshop.modules.social.entity.SocialReportStatus;
import com.smartshop.modules.social.entity.SocialTargetType;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialCommentRepository.SocialCommentTargetProjection;
import com.smartshop.modules.social.repository.SocialModerationLogRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.social.repository.SocialReportRepository;
import com.smartshop.modules.social.repository.SocialReportRepository.SocialReportTargetProjection;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class SocialModerationService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_NOTE_LENGTH = 1000;
    private static final int MAX_PREVIEW_LENGTH = 200;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final SocialReportRepository socialReportRepository;
    private final SocialModerationLogRepository socialModerationLogRepository;
    private final SocialPostRepository socialPostRepository;
    private final SocialCommentRepository socialCommentRepository;
    private final UserRepository userRepository;
    private final MediaLinkService mediaLinkService;

    public SocialModerationService(
        SocialReportRepository socialReportRepository,
        SocialModerationLogRepository socialModerationLogRepository,
        SocialPostRepository socialPostRepository,
        SocialCommentRepository socialCommentRepository,
        UserRepository userRepository,
        MediaLinkService mediaLinkService
    ) {
        this.socialReportRepository = socialReportRepository;
        this.socialModerationLogRepository = socialModerationLogRepository;
        this.socialPostRepository = socialPostRepository;
        this.socialCommentRepository = socialCommentRepository;
        this.userRepository = userRepository;
        this.mediaLinkService = mediaLinkService;
    }

    @Transactional
    public SocialReportResponse createReport(Long actorUserId, CreateSocialReportRequest request) {
        User reporter = requireActiveUser(actorUserId);
        if (request == null || request.getTargetType() == null || request.getReasonCode() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Invalid report request");
        }
        String normalizedDetail = normalizeOptionalText(
            request.getReasonDetail(),
            "REPORT_REASON_DETAIL_TOO_LONG",
            "Report reason detail must not exceed " + MAX_NOTE_LENGTH + " characters"
        );

        Long targetId = request.getTargetId();
        SocialTargetType targetType = request.getTargetType();
        Long targetAuthorUserId;

        if (targetType == SocialTargetType.POST) {
            if (targetId == null || targetId <= 0) {
                throw new ResourceNotFoundException("POST_NOT_FOUND", "Post not found");
            }
            // Lock social_posts FOR UPDATE to serialize concurrent reports and moderation on the same post.
            SocialPost post = socialPostRepository.lockByIdForUpdate(targetId)
                .filter(p -> p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));
            targetAuthorUserId = post.getAuthorUser().getId();
        } else {
            if (targetId == null || targetId <= 0) {
                throw new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found");
            }
            SocialCommentTargetProjection commentInfo = socialCommentRepository.findTargetInfoById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

            // Standard lock order: social_posts FOR UPDATE -> social_comments FOR UPDATE.
            socialPostRepository.lockByIdForUpdate(commentInfo.getPostId())
                .filter(p -> p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

            SocialComment comment = socialCommentRepository.lockByIdForUpdate(targetId)
                .filter(c -> c.getStatus() == SocialCommentStatus.VISIBLE)
                .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));
            targetAuthorUserId = comment.getAuthorUser().getId();
        }

        if (targetAuthorUserId.equals(actorUserId)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "CANNOT_REPORT_OWN_CONTENT",
                "You cannot report your own content"
            );
        }

        // Locking read avoids REPEATABLE READ stale snapshot after acquiring target locks.
        if (socialReportRepository.lockExistingReportId(targetType.name(), targetId, actorUserId).isPresent()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "DUPLICATE_REPORT",
                "You have already reported this content"
            );
        }

        SocialReport saved = socialReportRepository.saveAndFlush(SocialReport.builder()
            .targetType(targetType)
            .targetId(targetId)
            .reporterUser(reporter)
            .reasonCode(request.getReasonCode())
            .reasonDetail(normalizedDetail)
            .status(SocialReportStatus.PENDING)
            .build());

        return SocialReportResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<AdminSocialReportResponse> getReportsForAdmin(
        Long adminUserId,
        SocialReportStatus status,
        Integer page,
        Integer size
    ) {
        requireActiveUser(adminUserId);
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        PageRequest pageable = PageRequest.of(effectivePage, effectiveSize);

        Page<SocialReport> reports = status == null
            ? socialReportRepository.findByOrderByCreatedAtDescIdDesc(pageable)
            : socialReportRepository.findByStatusOrderByCreatedAtDescIdDesc(status, pageable);

        if (reports.isEmpty()) {
            return reports.map(r -> AdminSocialReportResponse.from(r, null));
        }

        List<Long> postIds = reports.getContent().stream()
            .filter(r -> r.getTargetType() == SocialTargetType.POST)
            .map(SocialReport::getTargetId)
            .distinct()
            .toList();
        List<Long> commentIds = reports.getContent().stream()
            .filter(r -> r.getTargetType() == SocialTargetType.COMMENT)
            .map(SocialReport::getTargetId)
            .distinct()
            .toList();

        Map<Long, SocialPost> postsById = new HashMap<>();
        if (!postIds.isEmpty()) {
            for (SocialPost post : socialPostRepository.findAllWithAuthorByIdIn(postIds)) {
                postsById.put(post.getId(), post);
            }
        }

        Map<Long, SocialComment> commentsById = new HashMap<>();
        if (!commentIds.isEmpty()) {
            for (SocialComment comment : socialCommentRepository.findAllWithAuthorByIdIn(commentIds)) {
                commentsById.put(comment.getId(), comment);
            }
        }

        return reports.map(report -> AdminSocialReportResponse.from(
            report,
            buildTargetPreview(report, postsById, commentsById)
        ));
    }

    private SocialReportTargetPreview buildTargetPreview(
        SocialReport report,
        Map<Long, SocialPost> postsById,
        Map<Long, SocialComment> commentsById
    ) {
        if (report.getTargetType() == SocialTargetType.POST) {
            SocialPost post = postsById.get(report.getTargetId());
            if (post == null) {
                return null;
            }
            return SocialReportTargetPreview.builder()
                .authorUserId(post.getAuthorUser().getId())
                .authorName(post.getAuthorUser().getFullName())
                .contentPreview(truncatePreview(post.getContent()))
                .targetStatus(post.getStatus().name())
                .deleted(post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null)
                .build();
        }
        SocialComment comment = commentsById.get(report.getTargetId());
        if (comment == null) {
            return null;
        }
        return SocialReportTargetPreview.builder()
            .authorUserId(comment.getAuthorUser().getId())
            .authorName(comment.getAuthorUser().getFullName())
            .contentPreview(truncatePreview(comment.getContent()))
            .targetStatus(comment.getStatus().name())
            .deleted(comment.getStatus() == SocialCommentStatus.DELETED || comment.getDeletedAt() != null)
            .build();
    }

    private String truncatePreview(String content) {
        if (content == null) {
            return null;
        }
        if (content.length() <= MAX_PREVIEW_LENGTH) {
            return content;
        }
        return content.substring(0, MAX_PREVIEW_LENGTH);
    }

    @Transactional
    public SocialReportResponse handleReport(
        Long adminUserId,
        Long reportId,
        HandleSocialReportRequest request
    ) {
        User admin = requireActiveUser(adminUserId);
        if (request == null || request.getAction() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Moderation action is required");
        }
        String normalizedNote = normalizeOptionalText(
            request.getNote(),
            "MODERATION_NOTE_TOO_LONG",
            "Moderation note must not exceed " + MAX_NOTE_LENGTH + " characters"
        );

        if (request.getAction() == SocialReportHandleAction.DISMISS) {
            return dismissReport(admin, reportId, normalizedNote);
        }

        SocialReportTargetProjection reportInfo = socialReportRepository.findTargetInfoById(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REPORT_NOT_FOUND", "Report not found"));

        if (reportInfo.getTargetType() == SocialTargetType.POST) {
            return resolveHidePostReport(admin, reportId, reportInfo.getTargetId(), normalizedNote);
        }
        return resolveHideCommentReport(admin, reportId, reportInfo.getTargetId(), normalizedNote);
    }

    @Transactional
    public SocialModerationLogResponse moderatePost(
        Long adminUserId,
        Long postId,
        ModerateSocialTargetRequest request
    ) {
        User admin = requireActiveUser(adminUserId);
        if (request == null || request.getAction() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Moderation action is required");
        }
        String normalizedReason = normalizeOptionalText(
            request.getReason(),
            "MODERATION_NOTE_TOO_LONG",
            "Moderation reason must not exceed " + MAX_NOTE_LENGTH + " characters"
        );

        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        if (post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_ALREADY_DELETED",
                "Cannot moderate a deleted post"
            );
        }

        SocialModerationAction action;
        String statusBefore = post.getStatus().name();
        String statusAfter;

        if (request.getAction() == SocialDirectModerationAction.HIDE) {
            if (post.getStatus() != SocialPostStatus.PUBLISHED) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "POST_ALREADY_HIDDEN",
                    "Post is already hidden"
                );
            }
            post.setStatus(SocialPostStatus.HIDDEN);
            statusAfter = SocialPostStatus.HIDDEN.name();
            action = SocialModerationAction.HIDE;
        } else {
            if (post.getStatus() != SocialPostStatus.HIDDEN) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "POST_NOT_HIDDEN",
                    "Only hidden posts can be restored"
                );
            }
            post.setStatus(SocialPostStatus.PUBLISHED);
            statusAfter = SocialPostStatus.PUBLISHED.name();
            action = SocialModerationAction.RESTORE;
        }

        socialPostRepository.saveAndFlush(post);

        SocialModerationLog log = socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(SocialTargetType.POST)
            .targetId(post.getId())
            .targetAuthorUser(post.getAuthorUser())
            .report(null)
            .actorUser(admin)
            .action(action)
            .statusBefore(statusBefore)
            .statusAfter(statusAfter)
            .reason(normalizedReason)
            .build());

        return SocialModerationLogResponse.from(log);
    }

    @Transactional
    public SocialModerationLogResponse moderateComment(
        Long adminUserId,
        Long commentId,
        ModerateSocialTargetRequest request
    ) {
        User admin = requireActiveUser(adminUserId);
        if (request == null || request.getAction() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Moderation action is required");
        }
        String normalizedReason = normalizeOptionalText(
            request.getReason(),
            "MODERATION_NOTE_TOO_LONG",
            "Moderation reason must not exceed " + MAX_NOTE_LENGTH + " characters"
        );

        SocialCommentTargetProjection commentInfo = socialCommentRepository.findTargetInfoById(commentId)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

        SocialPost post = socialPostRepository.lockByIdForUpdate(commentInfo.getPostId())
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        Long effectiveRootId = commentInfo.getRootCommentId() != null
            ? commentInfo.getRootCommentId()
            : commentInfo.getId();
        List<SocialComment> lockedTree = socialCommentRepository.lockRootTreeByIdAsc(effectiveRootId);

        SocialComment target = findInTree(lockedTree, commentId);
        if (target == null) {
            throw new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found");
        }

        if (post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_ALREADY_DELETED",
                "Cannot moderate comments on a deleted post"
            );
        }
        if (target.getStatus() == SocialCommentStatus.DELETED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "COMMENT_ALREADY_DELETED",
                "Cannot moderate a deleted comment"
            );
        }

        if (request.getAction() == SocialDirectModerationAction.HIDE) {
            if (target.getStatus() != SocialCommentStatus.VISIBLE) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "COMMENT_ALREADY_HIDDEN",
                    "Comment is already hidden"
                );
            }

            List<SocialComment> visibleSubtree = collectSubtreeByStatus(lockedTree, target, SocialCommentStatus.VISIBLE);
            SocialModerationLog log = socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
                .targetType(SocialTargetType.COMMENT)
                .targetId(target.getId())
                .targetAuthorUser(target.getAuthorUser())
                .report(null)
                .actorUser(admin)
                .action(SocialModerationAction.HIDE)
                .statusBefore(SocialCommentStatus.VISIBLE.name())
                .statusAfter(SocialCommentStatus.HIDDEN.name())
                .reason(normalizedReason)
                .build());

            for (SocialComment node : visibleSubtree) {
                node.setStatus(SocialCommentStatus.HIDDEN);
                node.setHiddenByLogId(log.getId());
            }
            socialCommentRepository.saveAllAndFlush(visibleSubtree);

            post.setCommentCount(Math.max(0, post.getCommentCount() - visibleSubtree.size()));
            socialPostRepository.saveAndFlush(post);

            return SocialModerationLogResponse.from(log);
        }

        // RESTORE
        if (target.getStatus() != SocialCommentStatus.HIDDEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "COMMENT_NOT_HIDDEN",
                "Only hidden comments can be restored"
            );
        }

        assertAllAncestorsVisible(lockedTree, target);

        Long batchLogId = target.getHiddenByLogId();
        if (batchLogId == null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "COMMENT_RESTORE_BATCH_MISSING",
                "Comment does not belong to a restorable moderation batch"
            );
        }

        List<SocialComment> batchNodes = collectRestorableBatch(lockedTree, target, batchLogId);
        if (batchNodes.isEmpty()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "COMMENT_NOT_HIDDEN",
                "No hidden comments in batch to restore"
            );
        }

        for (SocialComment node : batchNodes) {
            node.setStatus(SocialCommentStatus.VISIBLE);
            node.setHiddenByLogId(null);
        }
        socialCommentRepository.saveAllAndFlush(batchNodes);

        post.setCommentCount(post.getCommentCount() + batchNodes.size());
        socialPostRepository.saveAndFlush(post);

        SocialModerationLog log = socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(SocialTargetType.COMMENT)
            .targetId(target.getId())
            .targetAuthorUser(target.getAuthorUser())
            .report(null)
            .actorUser(admin)
            .action(SocialModerationAction.RESTORE)
            .statusBefore(SocialCommentStatus.HIDDEN.name())
            .statusAfter(SocialCommentStatus.VISIBLE.name())
            .reason(normalizedReason)
            .build());

        return SocialModerationLogResponse.from(log);
    }

    @Transactional(readOnly = true)
    public Page<SocialModerationLogResponse> getModerationLogs(
        Long adminUserId,
        SocialTargetType targetType,
        Long targetId,
        Long actorUserId,
        Integer page,
        Integer size
    ) {
        requireActiveUser(adminUserId);
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);

        Page<SocialModerationLog> logs = socialModerationLogRepository.findFiltered(
            targetType,
            targetId,
            actorUserId,
            PageRequest.of(effectivePage, effectiveSize)
        );
        if (logs.isEmpty()) {
            return logs.map(SocialModerationLogResponse::from);
        }

        List<Long> userIds = logs.getContent().stream()
            .flatMap(log -> java.util.stream.Stream.of(
                log.getActorUser().getId(),
                log.getTargetAuthorUser().getId()
            ))
            .distinct()
            .toList();

        Map<Long, String> userNamesById = new HashMap<>(userIds.size());
        for (User user : userRepository.findAllById(userIds)) {
            userNamesById.put(user.getId(), user.getFullName());
        }

        return logs.map(log -> SocialModerationLogResponse.from(
            log,
            userNamesById.get(log.getActorUser().getId()),
            userNamesById.get(log.getTargetAuthorUser().getId())
        ));
    }

    private SocialReportResponse dismissReport(User admin, Long reportId, String normalizedNote) {
        SocialReport report = socialReportRepository.lockByIdForUpdate(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REPORT_NOT_FOUND", "Report not found"));

        if (report.getStatus() != SocialReportStatus.PENDING) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REPORT_ALREADY_HANDLED",
                "Report has already been handled"
            );
        }

        User targetAuthor;
        String currentStatus;
        if (report.getTargetType() == SocialTargetType.POST) {
            SocialPost post = socialPostRepository.findById(report.getTargetId())
                .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));
            targetAuthor = post.getAuthorUser();
            currentStatus = post.getStatus().name();
        } else {
            SocialComment comment = socialCommentRepository.findWithPostById(report.getTargetId())
                .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));
            targetAuthor = comment.getAuthorUser();
            currentStatus = comment.getStatus().name();
        }

        report.setStatus(SocialReportStatus.DISMISSED);
        report.setHandledByUser(admin);
        report.setResolutionNote(normalizedNote);
        report.setHandledAt(LocalDateTime.now(APP_ZONE));
        socialReportRepository.saveAndFlush(report);

        socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(report.getTargetType())
            .targetId(report.getTargetId())
            .targetAuthorUser(targetAuthor)
            .report(report)
            .actorUser(admin)
            .action(SocialModerationAction.DISMISS_REPORT)
            .statusBefore(currentStatus)
            .statusAfter(currentStatus)
            .reason(normalizedNote)
            .build());

        return SocialReportResponse.from(report);
    }

    private SocialReportResponse resolveHidePostReport(
        User admin,
        Long reportId,
        Long postId,
        String normalizedNote
    ) {
        // Lock order: social_posts -> social_reports
        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        SocialReport report = socialReportRepository.lockByIdForUpdate(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REPORT_NOT_FOUND", "Report not found"));

        if (report.getStatus() != SocialReportStatus.PENDING) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REPORT_ALREADY_HANDLED",
                "Report has already been handled"
            );
        }

        if (post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_ALREADY_DELETED",
                "Cannot hide a deleted post"
            );
        }

        String statusBefore = post.getStatus().name();
        if (post.getStatus() == SocialPostStatus.PUBLISHED) {
            post.setStatus(SocialPostStatus.HIDDEN);
            socialPostRepository.saveAndFlush(post);
        }
        String statusAfter = post.getStatus().name();

        report.setStatus(SocialReportStatus.RESOLVED_HIDDEN);
        report.setHandledByUser(admin);
        report.setResolutionNote(normalizedNote);
        report.setHandledAt(LocalDateTime.now(APP_ZONE));
        socialReportRepository.saveAndFlush(report);

        socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(SocialTargetType.POST)
            .targetId(post.getId())
            .targetAuthorUser(post.getAuthorUser())
            .report(report)
            .actorUser(admin)
            .action(SocialModerationAction.RESOLVE_REPORT_HIDE)
            .statusBefore(statusBefore)
            .statusAfter(statusAfter)
            .reason(normalizedNote)
            .build());

        return SocialReportResponse.from(report);
    }

    private SocialReportResponse resolveHideCommentReport(
        User admin,
        Long reportId,
        Long commentId,
        String normalizedNote
    ) {
        // Lock order: social_posts -> social_comments (id ASC) -> social_reports
        SocialCommentTargetProjection commentInfo = socialCommentRepository.findTargetInfoById(commentId)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

        SocialPost post = socialPostRepository.lockByIdForUpdate(commentInfo.getPostId())
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        Long effectiveRootId = commentInfo.getRootCommentId() != null
            ? commentInfo.getRootCommentId()
            : commentInfo.getId();
        List<SocialComment> lockedTree = socialCommentRepository.lockRootTreeByIdAsc(effectiveRootId);

        SocialReport report = socialReportRepository.lockByIdForUpdate(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REPORT_NOT_FOUND", "Report not found"));

        if (report.getStatus() != SocialReportStatus.PENDING) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REPORT_ALREADY_HANDLED",
                "Report has already been handled"
            );
        }

        SocialComment target = findInTree(lockedTree, commentId);
        if (target == null) {
            throw new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found");
        }

        if (post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_ALREADY_DELETED",
                "Cannot moderate comments on a deleted post"
            );
        }
        if (target.getStatus() == SocialCommentStatus.DELETED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "COMMENT_ALREADY_DELETED",
                "Cannot hide a deleted comment"
            );
        }

        report.setStatus(SocialReportStatus.RESOLVED_HIDDEN);
        report.setHandledByUser(admin);
        report.setResolutionNote(normalizedNote);
        report.setHandledAt(LocalDateTime.now(APP_ZONE));
        socialReportRepository.saveAndFlush(report);

        if (target.getStatus() == SocialCommentStatus.VISIBLE) {
            List<SocialComment> visibleSubtree = collectSubtreeByStatus(lockedTree, target, SocialCommentStatus.VISIBLE);
            SocialModerationLog log = socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
                .targetType(SocialTargetType.COMMENT)
                .targetId(target.getId())
                .targetAuthorUser(target.getAuthorUser())
                .report(report)
                .actorUser(admin)
                .action(SocialModerationAction.RESOLVE_REPORT_HIDE)
                .statusBefore(SocialCommentStatus.VISIBLE.name())
                .statusAfter(SocialCommentStatus.HIDDEN.name())
                .reason(normalizedNote)
                .build());

            for (SocialComment node : visibleSubtree) {
                node.setStatus(SocialCommentStatus.HIDDEN);
                node.setHiddenByLogId(log.getId());
            }
            socialCommentRepository.saveAllAndFlush(visibleSubtree);

            post.setCommentCount(Math.max(0, post.getCommentCount() - visibleSubtree.size()));
            socialPostRepository.saveAndFlush(post);
        } else {
            // Already HIDDEN by prior moderation: preserve existing hidden_by_log_id and do not double-decrement.
            socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
                .targetType(SocialTargetType.COMMENT)
                .targetId(target.getId())
                .targetAuthorUser(target.getAuthorUser())
                .report(report)
                .actorUser(admin)
                .action(SocialModerationAction.RESOLVE_REPORT_HIDE)
                .statusBefore(SocialCommentStatus.HIDDEN.name())
                .statusAfter(SocialCommentStatus.HIDDEN.name())
                .reason(normalizedNote)
                .build());
        }

        return SocialReportResponse.from(report);
    }

    private SocialComment findInTree(List<SocialComment> tree, Long commentId) {
        for (SocialComment node : tree) {
            if (node.getId().equals(commentId)) {
                return node;
            }
        }
        return null;
    }

    private List<SocialComment> collectSubtreeByStatus(
        List<SocialComment> tree,
        SocialComment target,
        SocialCommentStatus expectedStatus
    ) {
        Map<Long, List<SocialComment>> childrenByParent = new HashMap<>();
        for (SocialComment node : tree) {
            if (node.getParentCommentId() != null) {
                childrenByParent
                    .computeIfAbsent(node.getParentCommentId(), ignored -> new ArrayList<>())
                    .add(node);
            }
        }

        List<SocialComment> collected = new ArrayList<>();
        if (target.getStatus() == expectedStatus) {
            collected.add(target);
        }

        Deque<Long> queue = new ArrayDeque<>();
        queue.add(target.getId());

        while (!queue.isEmpty()) {
            Long parentId = queue.poll();
            List<SocialComment> children = childrenByParent.get(parentId);
            if (children != null) {
                for (SocialComment child : children) {
                    if (!child.getId().equals(target.getId())) {
                        if (child.getStatus() == expectedStatus) {
                            collected.add(child);
                        }
                        queue.add(child.getId());
                    }
                }
            }
        }
        return collected;
    }

    private void assertAllAncestorsVisible(List<SocialComment> tree, SocialComment target) {
        Map<Long, SocialComment> byId = new HashMap<>(tree.size());
        for (SocialComment node : tree) {
            byId.put(node.getId(), node);
        }
        Long currentParentId = target.getParentCommentId();
        while (currentParentId != null) {
            SocialComment ancestor = byId.get(currentParentId);
            if (ancestor == null || ancestor.getStatus() != SocialCommentStatus.VISIBLE) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "ANCESTOR_COMMENT_NOT_VISIBLE",
                    "Cannot restore comment while an ancestor comment is hidden or deleted"
                );
            }
            currentParentId = ancestor.getParentCommentId();
        }
    }

    private List<SocialComment> collectRestorableBatch(
        List<SocialComment> tree,
        SocialComment target,
        Long batchLogId
    ) {
        Map<Long, List<SocialComment>> childrenByParent = new HashMap<>();
        for (SocialComment node : tree) {
            if (node.getParentCommentId() != null) {
                childrenByParent
                    .computeIfAbsent(node.getParentCommentId(), ignored -> new ArrayList<>())
                    .add(node);
            }
        }

        List<SocialComment> restorable = new ArrayList<>();
        if (target.getStatus() == SocialCommentStatus.HIDDEN && batchLogId.equals(target.getHiddenByLogId())) {
            restorable.add(target);
        } else {
            return restorable;
        }

        Deque<Long> queue = new ArrayDeque<>();
        queue.add(target.getId());

        while (!queue.isEmpty()) {
            Long parentId = queue.poll();
            List<SocialComment> children = childrenByParent.get(parentId);
            if (children != null) {
                for (SocialComment child : children) {
                    if (!child.getId().equals(target.getId())
                        && child.getStatus() == SocialCommentStatus.HIDDEN
                        && batchLogId.equals(child.getHiddenByLogId())) {
                        restorable.add(child);
                        queue.add(child.getId());
                    }
                }
            }
        }
        return restorable;
    }

    @Transactional
    public SocialModerationLogResponse adminDeletePost(Long adminUserId, Long postId, String reason) {
        User admin = requireActiveUser(adminUserId);
        if (postId == null || postId <= 0) {
            throw new ResourceNotFoundException("POST_NOT_FOUND", "Post not found");
        }
        String normalizedReason = normalizeOptionalText(
            reason,
            "MODERATION_NOTE_TOO_LONG",
            "Moderation reason must not exceed " + MAX_NOTE_LENGTH + " characters"
        );

        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        if (post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_ALREADY_DELETED",
                "Post has already been deleted"
            );
        }

        // Standard lock order: social_posts -> social_comments (id ASC) -> media_files (id ASC).
        List<Long> commentIds = socialCommentRepository.lockIdsByPostIdOrderByIdAsc(postId);

        // Detach post and comment media via MediaLinkService BEFORE transitioning status to DELETED.
        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_POST, List.of(postId));
        if (!commentIds.isEmpty()) {
            mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, commentIds);
        }

        String statusBefore = post.getStatus().name();
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        post.setStatus(SocialPostStatus.DELETED);
        post.setDeletedAt(now);
        post.setPinned(false);
        post.setPriorityLevel(0);
        post.setPriorityUntil(null);
        socialPostRepository.saveAndFlush(post);

        SocialModerationLog log = socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(SocialTargetType.POST)
            .targetId(post.getId())
            .targetAuthorUser(post.getAuthorUser())
            .report(null)
            .actorUser(admin)
            .action(SocialModerationAction.ADMIN_DELETE_POST)
            .statusBefore(statusBefore)
            .statusAfter(SocialPostStatus.DELETED.name())
            .reason(normalizedReason)
            .build());

        return SocialModerationLogResponse.from(log, admin.getFullName(), post.getAuthorUser().getFullName());
    }

    @Transactional
    public SocialModerationLogResponse adminDeleteComment(Long adminUserId, Long commentId, String reason) {
        User admin = requireActiveUser(adminUserId);
        if (commentId == null || commentId <= 0) {
            throw new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found");
        }
        String normalizedReason = normalizeOptionalText(
            reason,
            "MODERATION_NOTE_TOO_LONG",
            "Moderation reason must not exceed " + MAX_NOTE_LENGTH + " characters"
        );

        SocialCommentTargetProjection commentInfo = socialCommentRepository.findTargetInfoById(commentId)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

        SocialPost post = socialPostRepository.lockByIdForUpdate(commentInfo.getPostId())
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        Long effectiveRootId = commentInfo.getRootCommentId() != null
            ? commentInfo.getRootCommentId()
            : commentInfo.getId();
        List<SocialComment> lockedTree = socialCommentRepository.lockRootTreeByIdAsc(effectiveRootId);

        SocialComment target = findInTree(lockedTree, commentId);
        if (target == null) {
            throw new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found");
        }

        if (post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_ALREADY_DELETED",
                "Cannot delete comments on a deleted post"
            );
        }
        if (target.getStatus() == SocialCommentStatus.DELETED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "COMMENT_ALREADY_DELETED",
                "Comment has already been deleted"
            );
        }

        List<SocialComment> toDelete = collectSubtreeNotDeleted(lockedTree, target);
        List<Long> deletedCommentIds = toDelete.stream().map(SocialComment::getId).toList();

        int visibleDeletedCount = 0;
        for (SocialComment node : toDelete) {
            if (node.getStatus() == SocialCommentStatus.VISIBLE) {
                visibleDeletedCount++;
            }
        }

        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, deletedCommentIds);

        String statusBefore = target.getStatus().name();
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        for (SocialComment node : toDelete) {
            node.setStatus(SocialCommentStatus.DELETED);
            node.setHiddenByLogId(null);
            node.setDeletedAt(now);
        }
        socialCommentRepository.saveAllAndFlush(toDelete);

        if (visibleDeletedCount > 0) {
            post.setCommentCount(Math.max(0, post.getCommentCount() - visibleDeletedCount));
            socialPostRepository.saveAndFlush(post);
        }

        SocialModerationLog log = socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(SocialTargetType.COMMENT)
            .targetId(target.getId())
            .targetAuthorUser(target.getAuthorUser())
            .report(null)
            .actorUser(admin)
            .action(SocialModerationAction.ADMIN_DELETE_COMMENT)
            .statusBefore(statusBefore)
            .statusAfter(SocialCommentStatus.DELETED.name())
            .reason(normalizedReason)
            .build());

        return SocialModerationLogResponse.from(log, admin.getFullName(), target.getAuthorUser().getFullName());
    }

    @Transactional
    public AdminSocialPostPriorityResponse updatePostPin(
        Long adminUserId,
        Long postId,
        UpdateSocialPostPinRequest request
    ) {
        User admin = requireActiveUser(adminUserId);
        if (request == null || request.getPinned() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "pinned is required");
        }
        SocialPost post = lockModifiablePostForPriority(postId, request.getPinned());
        boolean nextPinned = Boolean.TRUE.equals(request.getPinned());
        LocalDateTime nextUntil = Boolean.TRUE.equals(request.getClearPriorityUntil())
            ? null
            : (request.getPriorityUntil() != null ? request.getPriorityUntil() : post.getPriorityUntil());

        SocialModerationAction action = nextPinned
            ? SocialModerationAction.PIN_POST
            : SocialModerationAction.UNPIN_POST;

        return applyPriorityUpdate(
            admin,
            post,
            nextPinned,
            post.getPriorityLevel(),
            nextUntil,
            action,
            request.getReason()
        );
    }

    @Transactional
    public AdminSocialPostPriorityResponse updatePostPriority(
        Long adminUserId,
        Long postId,
        UpdateSocialPostPriorityRequest request
    ) {
        User admin = requireActiveUser(adminUserId);
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Priority update request is required");
        }
        if (request.getPriorityLevel() != null
            && (request.getPriorityLevel() < 0 || request.getPriorityLevel() > 1000)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PRIORITY_LEVEL",
                "priorityLevel must be between 0 and 1000"
            );
        }

        boolean enablingPriority = Boolean.TRUE.equals(request.getPinned())
            || (request.getPriorityLevel() != null && request.getPriorityLevel() > 0);
        SocialPost post = lockModifiablePostForPriority(postId, enablingPriority);

        boolean nextPinned = request.getPinned() != null ? request.getPinned() : post.isPinned();
        int nextLevel = request.getPriorityLevel() != null ? request.getPriorityLevel() : post.getPriorityLevel();
        LocalDateTime nextUntil = Boolean.TRUE.equals(request.getClearPriorityUntil())
            ? null
            : (request.getPriorityUntil() != null ? request.getPriorityUntil() : post.getPriorityUntil());

        return applyPriorityUpdate(
            admin,
            post,
            nextPinned,
            nextLevel,
            nextUntil,
            SocialModerationAction.UPDATE_PRIORITY,
            request.getReason()
        );
    }

    @Transactional
    public AdminSocialPostPriorityResponse resetPostPriority(Long adminUserId, Long postId, String reason) {
        User admin = requireActiveUser(adminUserId);
        SocialPost post = lockModifiablePostForPriority(postId, false);
        return applyPriorityUpdate(
            admin,
            post,
            false,
            0,
            null,
            SocialModerationAction.RESET_PRIORITY,
            reason
        );
    }

    private SocialPost lockModifiablePostForPriority(Long postId, boolean enablingPriority) {
        if (postId == null || postId <= 0) {
            throw new ResourceNotFoundException("POST_NOT_FOUND", "Post not found");
        }
        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        if (post.getStatus() == SocialPostStatus.DELETED || post.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_ALREADY_DELETED",
                "Cannot modify pin or priority on a deleted post"
            );
        }
        if (enablingPriority && post.getStatus() == SocialPostStatus.HIDDEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "POST_HIDDEN_CANNOT_PRIORITIZE",
                "Cannot pin or prioritize a hidden post"
            );
        }
        return post;
    }

    private AdminSocialPostPriorityResponse applyPriorityUpdate(
        User admin,
        SocialPost post,
        boolean nextPinned,
        int nextLevel,
        LocalDateTime nextUntil,
        SocialModerationAction action,
        String rawReason
    ) {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        if (nextUntil != null && !nextUntil.isAfter(now)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PRIORITY_UNTIL",
                "priorityUntil must be in the future"
            );
        }
        String normalizedReason = normalizeOptionalText(
            rawReason,
            "MODERATION_NOTE_TOO_LONG",
            "Moderation reason must not exceed " + MAX_NOTE_LENGTH + " characters"
        );

        boolean oldPinned = post.isPinned();
        int oldLevel = post.getPriorityLevel();
        LocalDateTime oldUntil = post.getPriorityUntil();

        post.setPinned(nextPinned);
        post.setPriorityLevel(nextLevel);
        post.setPriorityUntil(nextUntil);
        post.setPriorityUpdatedAt(now);
        post.setPriorityUpdatedBy(admin);
        SocialPost saved = socialPostRepository.saveAndFlush(post);

        String auditReason = buildPriorityAuditReason(
            oldPinned, oldLevel, oldUntil,
            nextPinned, nextLevel, nextUntil,
            normalizedReason
        );

        socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(SocialTargetType.POST)
            .targetId(saved.getId())
            .targetAuthorUser(saved.getAuthorUser())
            .report(null)
            .actorUser(admin)
            .action(action)
            .statusBefore(saved.getStatus().name())
            .statusAfter(saved.getStatus().name())
            .reason(auditReason)
            .build());

        return AdminSocialPostPriorityResponse.from(saved);
    }

    private String buildPriorityAuditReason(
        boolean oldPinned,
        int oldLevel,
        LocalDateTime oldUntil,
        boolean newPinned,
        int newLevel,
        LocalDateTime newUntil,
        String userReason
    ) {
        String stateChange = String.format(
            "before[pinned=%s,level=%d,until=%s] -> after[pinned=%s,level=%d,until=%s]",
            oldPinned,
            oldLevel,
            oldUntil != null ? oldUntil.toString() : "NULL",
            newPinned,
            newLevel,
            newUntil != null ? newUntil.toString() : "NULL"
        );
        String combined = userReason != null ? stateChange + " | " + userReason : stateChange;
        return combined.length() <= MAX_NOTE_LENGTH ? combined : combined.substring(0, MAX_NOTE_LENGTH);
    }

    private List<SocialComment> collectSubtreeNotDeleted(List<SocialComment> tree, SocialComment target) {
        Map<Long, List<SocialComment>> childrenByParent = new HashMap<>();
        for (SocialComment node : tree) {
            if (node.getParentCommentId() != null) {
                childrenByParent
                    .computeIfAbsent(node.getParentCommentId(), ignored -> new ArrayList<>())
                    .add(node);
            }
        }
        List<SocialComment> collected = new ArrayList<>();
        if (target.getStatus() != SocialCommentStatus.DELETED) {
            collected.add(target);
        }
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(target.getId());
        while (!queue.isEmpty()) {
            Long parentId = queue.poll();
            List<SocialComment> children = childrenByParent.get(parentId);
            if (children != null) {
                for (SocialComment child : children) {
                    if (!child.getId().equals(target.getId()) && child.getStatus() != SocialCommentStatus.DELETED) {
                        collected.add(child);
                        queue.add(child.getId());
                    }
                }
            }
        }
        return collected;
    }

    private User requireActiveUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        return userRepository.findById(userId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
    }

    private String normalizeOptionalText(String raw, String errorCode, String message) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_NOTE_LENGTH) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, errorCode, message);
        }
        return trimmed;
    }

    private int resolvePage(Integer page) {
        int effective = page == null ? 0 : page;
        if (effective < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        return effective;
    }

    private int resolveBoundedSize(Integer size) {
        int effective = size == null ? DEFAULT_PAGE_SIZE : size;
        if (effective <= 0 || effective > MAX_PAGE_SIZE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PAGE_SIZE",
                "Page size must be between 1 and " + MAX_PAGE_SIZE
            );
        }
        return effective;
    }
}
