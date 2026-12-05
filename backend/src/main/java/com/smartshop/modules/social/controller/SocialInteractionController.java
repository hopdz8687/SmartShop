package com.smartshop.modules.social.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.social.dto.CreateSocialCommentRequest;
import com.smartshop.modules.social.dto.CreateSocialReportRequest;
import com.smartshop.modules.social.dto.CreateSocialShareRequest;
import com.smartshop.modules.social.dto.PutSocialReactionRequest;
import com.smartshop.modules.social.dto.SocialCommentNodeResponse;
import com.smartshop.modules.social.dto.SocialCommentReactionSummaryResponse;
import com.smartshop.modules.social.dto.SocialReactionSummaryResponse;
import com.smartshop.modules.social.dto.SocialReportResponse;
import com.smartshop.modules.social.dto.SocialShareResponse;
import com.smartshop.modules.social.dto.UpdateSocialCommentRequest;
import com.smartshop.modules.social.service.SocialCommentReactionService;
import com.smartshop.modules.social.service.SocialCommentService;
import com.smartshop.modules.social.service.SocialModerationService;
import com.smartshop.modules.social.service.SocialReactionService;
import com.smartshop.modules.social.service.SocialShareService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1/social")
public class SocialInteractionController {

    private final SocialReactionService socialReactionService;
    private final SocialCommentReactionService socialCommentReactionService;
    private final SocialCommentService socialCommentService;
    private final SocialShareService socialShareService;
    private final SocialModerationService socialModerationService;

    public SocialInteractionController(
        SocialReactionService socialReactionService,
        SocialCommentReactionService socialCommentReactionService,
        SocialCommentService socialCommentService,
        SocialShareService socialShareService,
        SocialModerationService socialModerationService
    ) {
        this.socialReactionService = socialReactionService;
        this.socialCommentReactionService = socialCommentReactionService;
        this.socialCommentService = socialCommentService;
        this.socialShareService = socialShareService;
        this.socialModerationService = socialModerationService;
    }

    @PutMapping("/posts/{postId}/reaction")
    public ResponseEntity<ApiResponse<SocialReactionSummaryResponse>> putReaction(
        @PathVariable("postId") Long postId,
        @RequestBody(required = false) PutSocialReactionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialReactionSummaryResponse response = socialReactionService.putReaction(actorUserId, postId, request);
        return ResponseEntity.ok(ApiResponse.ok("Reaction updated", response));
    }

    @DeleteMapping("/posts/{postId}/reaction")
    public ResponseEntity<ApiResponse<SocialReactionSummaryResponse>> deleteReaction(
        @PathVariable("postId") Long postId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialReactionSummaryResponse response = socialReactionService.deleteReaction(actorUserId, postId);
        return ResponseEntity.ok(ApiResponse.ok("Reaction removed", response));
    }

    @GetMapping("/posts/{postId}/comments")
    public ResponseEntity<ApiResponse<Page<SocialCommentNodeResponse>>> getRootComments(
        @PathVariable("postId") Long postId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @RequestParam(value = "replyLimit", required = false) Integer replyLimit,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<SocialCommentNodeResponse> comments = socialCommentService.getRootComments(
            postId,
            viewerUserId,
            page,
            size,
            replyLimit
        );
        return ResponseEntity.ok(ApiResponse.ok("Comments retrieved", comments));
    }

    @GetMapping("/comments/{commentId}/replies")
    public ResponseEntity<ApiResponse<Page<SocialCommentNodeResponse>>> getReplies(
        @PathVariable("commentId") Long commentId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<SocialCommentNodeResponse> replies = socialCommentService.getReplies(
            commentId,
            viewerUserId,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Replies retrieved", replies));
    }

    @PostMapping("/posts/{postId}/comments")
    public ResponseEntity<ApiResponse<SocialCommentNodeResponse>> createComment(
        @PathVariable("postId") Long postId,
        @RequestBody(required = false) CreateSocialCommentRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialCommentNodeResponse created = socialCommentService.createComment(actorUserId, postId, request);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Comment created successfully", created));
    }

    @PutMapping("/comments/{commentId}")
    public ResponseEntity<ApiResponse<SocialCommentNodeResponse>> updateComment(
        @PathVariable("commentId") Long commentId,
        @RequestBody(required = false) UpdateSocialCommentRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialCommentNodeResponse updated = socialCommentService.updateComment(actorUserId, commentId, request);
        return ResponseEntity.ok(ApiResponse.ok("Comment updated successfully", updated));
    }

    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<ApiResponse<Void>> deleteComment(
        @PathVariable("commentId") Long commentId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        socialCommentService.deleteComment(actorUserId, commentId);
        return ResponseEntity.ok(ApiResponse.ok("Comment deleted successfully", null));
    }

    @PutMapping("/comments/{commentId}/reaction")
    public ResponseEntity<ApiResponse<SocialCommentReactionSummaryResponse>> putCommentReaction(
        @PathVariable("commentId") Long commentId,
        @RequestBody(required = false) PutSocialReactionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialCommentReactionSummaryResponse response = socialCommentReactionService.putReaction(
            actorUserId,
            commentId,
            request
        );
        return ResponseEntity.ok(ApiResponse.ok("Comment reaction updated", response));
    }

    @DeleteMapping("/comments/{commentId}/reaction")
    public ResponseEntity<ApiResponse<SocialCommentReactionSummaryResponse>> deleteCommentReaction(
        @PathVariable("commentId") Long commentId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialCommentReactionSummaryResponse response = socialCommentReactionService.deleteReaction(
            actorUserId,
            commentId
        );
        return ResponseEntity.ok(ApiResponse.ok("Comment reaction removed", response));
    }

    @PostMapping("/posts/{postId}/shares")
    public ResponseEntity<ApiResponse<SocialShareResponse>> sharePost(
        @PathVariable("postId") Long postId,
        @RequestBody(required = false) CreateSocialShareRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialShareResponse response = socialShareService.sharePost(actorUserId, postId, request);
        return ResponseEntity.ok(ApiResponse.ok("Post shared", response));
    }

    @PostMapping("/reports")
    public ResponseEntity<ApiResponse<SocialReportResponse>> createReport(
        @Valid @RequestBody CreateSocialReportRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialReportResponse created = socialModerationService.createReport(actorUserId, request);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Report submitted", created));
    }
}
