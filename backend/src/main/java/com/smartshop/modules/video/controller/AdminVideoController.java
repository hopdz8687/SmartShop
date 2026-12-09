package com.smartshop.modules.video.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.video.dto.AdminVideoActionRequest;
import com.smartshop.modules.video.dto.AdminVideoDetailResponse;
import com.smartshop.modules.video.dto.AdminVideoPriorityResponse;
import com.smartshop.modules.video.dto.AdminVideoSummaryResponse;
import com.smartshop.modules.video.dto.UpdateVideoPriorityRequest;
import com.smartshop.modules.video.dto.VideoCommentResponse;
import com.smartshop.modules.video.dto.VideoModerationLogResponse;
import com.smartshop.modules.video.entity.VideoModerationAction;
import com.smartshop.modules.video.entity.VideoModerationTargetType;
import com.smartshop.modules.video.service.AdminVideoService;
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
@RequestMapping("/api/v1/admin/videos")
@PreAuthorize("hasRole('ADMIN')")
public class AdminVideoController {

    private final AdminVideoService adminVideoService;

    public AdminVideoController(AdminVideoService adminVideoService) {
        this.adminVideoService = adminVideoService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminVideoSummaryResponse>>> listVideos(
        @RequestParam(value = "keyword", required = false) String keyword,
        @RequestParam(value = "userId", required = false) Long userId,
        @RequestParam(value = "productId", required = false) Long productId,
        @RequestParam(value = "pinnedOnly", required = false) Boolean pinnedOnly,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @RequestParam(value = "sort", required = false) String sort,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<AdminVideoSummaryResponse> videos = adminVideoService.listVideos(
            adminUserId,
            keyword,
            userId,
            productId,
            pinnedOnly,
            page,
            size,
            sort
        );
        return ResponseEntity.ok(ApiResponse.ok("Admin videos retrieved", videos));
    }

    @GetMapping("/{videoId}")
    public ResponseEntity<ApiResponse<AdminVideoDetailResponse>> getVideoDetail(
        @PathVariable("videoId") Long videoId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminVideoDetailResponse detail = adminVideoService.getVideoDetail(adminUserId, videoId);
        return ResponseEntity.ok(ApiResponse.ok("Admin video detail retrieved", detail));
    }

    @GetMapping("/{videoId}/comments")
    public ResponseEntity<ApiResponse<Page<VideoCommentResponse>>> getVideoComments(
        @PathVariable("videoId") Long videoId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<VideoCommentResponse> comments = adminVideoService.getVideoComments(adminUserId, videoId, page, size);
        return ResponseEntity.ok(ApiResponse.ok("Admin video comments retrieved", comments));
    }

    @GetMapping("/moderation-logs")
    public ResponseEntity<ApiResponse<Page<VideoModerationLogResponse>>> getModerationLogs(
        @RequestParam(value = "targetType", required = false) VideoModerationTargetType targetType,
        @RequestParam(value = "targetId", required = false) Long targetId,
        @RequestParam(value = "actorUserId", required = false) Long actorUserId,
        @RequestParam(value = "action", required = false) VideoModerationAction action,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<VideoModerationLogResponse> logs = adminVideoService.getModerationLogs(
            adminUserId,
            targetType,
            targetId,
            actorUserId,
            action,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Video moderation logs retrieved", logs));
    }

    @DeleteMapping("/{videoId}")
    public ResponseEntity<ApiResponse<VideoModerationLogResponse>> deleteVideo(
        @PathVariable("videoId") Long videoId,
        @RequestBody(required = false) AdminVideoActionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        VideoModerationLogResponse log = adminVideoService.deleteVideo(
            adminUserId,
            videoId,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Video deleted by admin", log));
    }

    @DeleteMapping("/{videoId}/comments/{commentId}")
    public ResponseEntity<ApiResponse<VideoModerationLogResponse>> deleteComment(
        @PathVariable("videoId") Long videoId,
        @PathVariable("commentId") Long commentId,
        @RequestBody(required = false) AdminVideoActionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        VideoModerationLogResponse log = adminVideoService.deleteComment(
            adminUserId,
            videoId,
            commentId,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Video comment deleted by admin", log));
    }

    @PutMapping("/{videoId}/priority")
    public ResponseEntity<ApiResponse<AdminVideoPriorityResponse>> updateVideoPriority(
        @PathVariable("videoId") Long videoId,
        @Valid @RequestBody UpdateVideoPriorityRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminVideoPriorityResponse updated = adminVideoService.updateVideoPriority(adminUserId, videoId, request);
        return ResponseEntity.ok(ApiResponse.ok("Video priority updated", updated));
    }

    @PostMapping("/{videoId}/priority/reset")
    public ResponseEntity<ApiResponse<AdminVideoPriorityResponse>> resetVideoPriority(
        @PathVariable("videoId") Long videoId,
        @RequestBody(required = false) AdminVideoActionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminVideoPriorityResponse updated = adminVideoService.resetVideoPriority(
            adminUserId,
            videoId,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Video priority reset", updated));
    }
}
