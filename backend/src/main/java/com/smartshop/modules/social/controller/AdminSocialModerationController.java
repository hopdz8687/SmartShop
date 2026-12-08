package com.smartshop.modules.social.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.social.dto.AdminDeleteSocialRequest;
import com.smartshop.modules.social.dto.AdminSocialCommentNodeResponse;
import com.smartshop.modules.social.dto.AdminSocialPostDetailResponse;
import com.smartshop.modules.social.dto.AdminSocialPostPriorityResponse;
import com.smartshop.modules.social.dto.AdminSocialPostSummaryResponse;
import com.smartshop.modules.social.dto.AdminSocialReportResponse;
import com.smartshop.modules.social.dto.HandleSocialReportRequest;
import com.smartshop.modules.social.dto.ModerateSocialTargetRequest;
import com.smartshop.modules.social.dto.SocialModerationLogResponse;
import com.smartshop.modules.social.dto.SocialReportResponse;
import com.smartshop.modules.social.dto.UpdateSocialPostPinRequest;
import com.smartshop.modules.social.dto.UpdateSocialPostPriorityRequest;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReportStatus;
import com.smartshop.modules.social.entity.SocialTargetType;
import com.smartshop.modules.social.service.AdminSocialQueryService;
import com.smartshop.modules.social.service.SocialModerationService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/social")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSocialModerationController {

    private final SocialModerationService socialModerationService;
    private final AdminSocialQueryService adminSocialQueryService;

    public AdminSocialModerationController(
        SocialModerationService socialModerationService,
        AdminSocialQueryService adminSocialQueryService
    ) {
        this.socialModerationService = socialModerationService;
        this.adminSocialQueryService = adminSocialQueryService;
    }

    @GetMapping("/posts")
    public ResponseEntity<ApiResponse<Page<AdminSocialPostSummaryResponse>>> getPosts(
        @RequestParam(value = "keyword", required = false) String keyword,
        @RequestParam(value = "status", required = false) SocialPostStatus status,
        @RequestParam(value = "authorUserId", required = false) Long authorUserId,
        @RequestParam(value = "hasMedia", required = false) Boolean hasMedia,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @RequestParam(value = "sort", required = false) String sort,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<AdminSocialPostSummaryResponse> posts = adminSocialQueryService.getPostsForAdmin(
            adminUserId,
            status,
            authorUserId,
            keyword,
            hasMedia,
            page,
            size,
            sort
        );
        return ResponseEntity.ok(ApiResponse.ok("Social posts retrieved", posts));
    }

    @GetMapping("/posts/{postId}")
    public ResponseEntity<ApiResponse<AdminSocialPostDetailResponse>> getPostDetail(
        @PathVariable("postId") Long postId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminSocialPostDetailResponse post = adminSocialQueryService.getPostDetailForAdmin(adminUserId, postId);
        return ResponseEntity.ok(ApiResponse.ok("Social post retrieved", post));
    }

    @GetMapping("/posts/{postId}/comments")
    public ResponseEntity<ApiResponse<Page<AdminSocialCommentNodeResponse>>> getPostComments(
        @PathVariable("postId") Long postId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<AdminSocialCommentNodeResponse> comments = adminSocialQueryService.getPostCommentsForAdmin(
            adminUserId,
            postId,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Social post comments retrieved", comments));
    }

    @GetMapping("/reports")
    public ResponseEntity<ApiResponse<Page<AdminSocialReportResponse>>> getReports(
        @RequestParam(value = "status", required = false) SocialReportStatus status,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<AdminSocialReportResponse> reports = socialModerationService.getReportsForAdmin(
            adminUserId,
            status,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Social reports retrieved", reports));
    }

    @PostMapping("/reports/{reportId}/handle")
    public ResponseEntity<ApiResponse<SocialReportResponse>> handleReport(
        @PathVariable("reportId") Long reportId,
        @Valid @RequestBody HandleSocialReportRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialReportResponse handled = socialModerationService.handleReport(adminUserId, reportId, request);
        return ResponseEntity.ok(ApiResponse.ok("Social report handled", handled));
    }

    @PostMapping("/posts/{postId}/moderate")
    public ResponseEntity<ApiResponse<SocialModerationLogResponse>> moderatePost(
        @PathVariable("postId") Long postId,
        @Valid @RequestBody ModerateSocialTargetRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialModerationLogResponse log = socialModerationService.moderatePost(adminUserId, postId, request);
        return ResponseEntity.ok(ApiResponse.ok("Post moderation processed", log));
    }

    @PostMapping("/comments/{commentId}/moderate")
    public ResponseEntity<ApiResponse<SocialModerationLogResponse>> moderateComment(
        @PathVariable("commentId") Long commentId,
        @Valid @RequestBody ModerateSocialTargetRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialModerationLogResponse log = socialModerationService.moderateComment(adminUserId, commentId, request);
        return ResponseEntity.ok(ApiResponse.ok("Comment moderation processed", log));
    }

    @GetMapping("/moderation-logs")
    public ResponseEntity<ApiResponse<Page<SocialModerationLogResponse>>> getModerationLogs(
        @RequestParam(value = "targetType", required = false) SocialTargetType targetType,
        @RequestParam(value = "targetId", required = false) Long targetId,
        @RequestParam(value = "actorUserId", required = false) Long actorUserId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<SocialModerationLogResponse> logs = socialModerationService.getModerationLogs(
            adminUserId,
            targetType,
            targetId,
            actorUserId,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Social moderation logs retrieved", logs));
    }

    @DeleteMapping("/posts/{postId}")
    public ResponseEntity<ApiResponse<SocialModerationLogResponse>> deletePost(
        @PathVariable("postId") Long postId,
        @RequestBody(required = false) AdminDeleteSocialRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialModerationLogResponse log = socialModerationService.adminDeletePost(
            adminUserId,
            postId,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Post deleted by admin", log));
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<ApiResponse<SocialModerationLogResponse>> deleteComment(
        @PathVariable("commentId") Long commentId,
        @RequestBody(required = false) AdminDeleteSocialRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialModerationLogResponse log = socialModerationService.adminDeleteComment(
            adminUserId,
            commentId,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Comment deleted by admin", log));
    }

    @PutMapping("/posts/{postId}/pin")
    public ResponseEntity<ApiResponse<AdminSocialPostPriorityResponse>> updatePostPin(
        @PathVariable("postId") Long postId,
        @Valid @RequestBody UpdateSocialPostPinRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminSocialPostPriorityResponse updated = socialModerationService.updatePostPin(adminUserId, postId, request);
        return ResponseEntity.ok(ApiResponse.ok("Post pin status updated", updated));
    }

    @PutMapping("/posts/{postId}/priority")
    public ResponseEntity<ApiResponse<AdminSocialPostPriorityResponse>> updatePostPriority(
        @PathVariable("postId") Long postId,
        @Valid @RequestBody UpdateSocialPostPriorityRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminSocialPostPriorityResponse updated = socialModerationService.updatePostPriority(adminUserId, postId, request);
        return ResponseEntity.ok(ApiResponse.ok("Post priority updated", updated));
    }

    @PostMapping("/posts/{postId}/priority/reset")
    public ResponseEntity<ApiResponse<AdminSocialPostPriorityResponse>> resetPostPriority(
        @PathVariable("postId") Long postId,
        @RequestBody(required = false) AdminDeleteSocialRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminSocialPostPriorityResponse updated = socialModerationService.resetPostPriority(
            adminUserId,
            postId,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Post priority reset", updated));
    }
}
