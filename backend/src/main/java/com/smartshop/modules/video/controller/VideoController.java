package com.smartshop.modules.video.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.video.dto.CreateVideoCommentRequest;
import com.smartshop.modules.video.dto.CreateVideoRequest;
import com.smartshop.modules.video.dto.VideoCommentLikeResponse;
import com.smartshop.modules.video.dto.VideoCommentResponse;
import com.smartshop.modules.video.dto.VideoFeedResponse;
import com.smartshop.modules.video.dto.VideoLikeResponse;
import com.smartshop.modules.video.dto.VideoResponse;
import com.smartshop.modules.video.service.VideoInteractionService;
import com.smartshop.modules.video.service.VideoService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class VideoController {

    private final VideoService videoService;
    private final VideoInteractionService videoInteractionService;

    public VideoController(
        VideoService videoService,
        VideoInteractionService videoInteractionService
    ) {
        this.videoService = videoService;
        this.videoInteractionService = videoInteractionService;
    }

    @GetMapping("/videos/feed")
    public ResponseEntity<ApiResponse<VideoFeedResponse>> getPublicFeed(
        @RequestParam(value = "cursor", required = false) String cursor,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        VideoFeedResponse feed = videoService.getPublicFeed(cursor, size, viewerUserId);
        return ResponseEntity.ok(ApiResponse.ok("Video feed retrieved", feed));
    }

    @GetMapping("/videos/{videoId}")
    public ResponseEntity<ApiResponse<VideoResponse>> getPublicVideoDetail(
        @PathVariable("videoId") Long videoId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        VideoResponse detail = videoService.getPublicVideoDetail(videoId, viewerUserId);
        return ResponseEntity.ok(ApiResponse.ok("Video detail retrieved", detail));
    }

    @PostMapping("/videos")
    public ResponseEntity<ApiResponse<VideoResponse>> publishVideo(
        @Valid @RequestBody CreateVideoRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long publisherUserId = currentUser != null ? currentUser.getUserId() : null;
        VideoResponse created = videoService.publishVideo(publisherUserId, request);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Video published successfully", created));
    }

    @DeleteMapping("/videos/{videoId}")
    public ResponseEntity<ApiResponse<Void>> deleteVideo(
        @PathVariable("videoId") Long videoId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        videoService.deleteVideo(actorUserId, videoId);
        return ResponseEntity.ok(ApiResponse.ok("Video deleted successfully", null));
    }

    @GetMapping("/users/me/videos")
    public ResponseEntity<ApiResponse<Page<VideoResponse>>> getMyVideos(
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        Page<VideoResponse> videos = videoService.getMyVideos(userId, page, size);
        return ResponseEntity.ok(ApiResponse.ok("My videos retrieved", videos));
    }

    @GetMapping("/users/{userId:\\d+}/videos")
    public ResponseEntity<ApiResponse<Page<VideoResponse>>> getPublicUserVideos(
        @PathVariable("userId") Long userId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<VideoResponse> videos = videoService.getPublicUserVideos(userId, viewerUserId, page, size);
        return ResponseEntity.ok(ApiResponse.ok("User videos retrieved", videos));
    }

    @PostMapping("/videos/{videoId}/likes")
    public ResponseEntity<ApiResponse<VideoLikeResponse>> likeVideo(
        @PathVariable("videoId") Long videoId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        VideoLikeResponse response = videoInteractionService.likeVideo(userId, videoId);
        return ResponseEntity.ok(ApiResponse.ok("Video liked", response));
    }

    @DeleteMapping("/videos/{videoId}/likes")
    public ResponseEntity<ApiResponse<VideoLikeResponse>> unlikeVideo(
        @PathVariable("videoId") Long videoId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        VideoLikeResponse response = videoInteractionService.unlikeVideo(userId, videoId);
        return ResponseEntity.ok(ApiResponse.ok("Video unliked", response));
    }

    @GetMapping("/videos/{videoId}/comments")
    public ResponseEntity<ApiResponse<Page<VideoCommentResponse>>> getComments(
        @PathVariable("videoId") Long videoId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @RequestParam(value = "replyLimit", required = false) Integer replyLimit,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<VideoCommentResponse> comments = videoInteractionService.getComments(
            videoId,
            viewerUserId,
            page,
            size,
            replyLimit
        );
        return ResponseEntity.ok(ApiResponse.ok("Video comments retrieved", comments));
    }

    @GetMapping("/videos/{videoId}/comments/{commentId}/replies")
    public ResponseEntity<ApiResponse<Page<VideoCommentResponse>>> getReplies(
        @PathVariable("videoId") Long videoId,
        @PathVariable("commentId") Long commentId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<VideoCommentResponse> replies = videoInteractionService.getReplies(
            videoId,
            commentId,
            viewerUserId,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Video comment replies retrieved", replies));
    }

    @PostMapping("/videos/{videoId}/comments")
    public ResponseEntity<ApiResponse<VideoCommentResponse>> createComment(
        @PathVariable("videoId") Long videoId,
        @Valid @RequestBody CreateVideoCommentRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        VideoCommentResponse created = videoInteractionService.createComment(userId, videoId, request);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Comment created successfully", created));
    }

    @DeleteMapping("/videos/{videoId}/comments/{commentId}")
    public ResponseEntity<ApiResponse<Void>> deleteComment(
        @PathVariable("videoId") Long videoId,
        @PathVariable("commentId") Long commentId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        videoInteractionService.deleteComment(userId, videoId, commentId);
        return ResponseEntity.ok(ApiResponse.ok("Comment deleted successfully", null));
    }

    @PostMapping("/videos/{videoId}/comments/{commentId}/likes")
    public ResponseEntity<ApiResponse<VideoCommentLikeResponse>> likeComment(
        @PathVariable("videoId") Long videoId,
        @PathVariable("commentId") Long commentId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        VideoCommentLikeResponse response = videoInteractionService.likeComment(userId, videoId, commentId);
        return ResponseEntity.ok(ApiResponse.ok("Video comment liked", response));
    }

    @DeleteMapping("/videos/{videoId}/comments/{commentId}/likes")
    public ResponseEntity<ApiResponse<VideoCommentLikeResponse>> unlikeComment(
        @PathVariable("videoId") Long videoId,
        @PathVariable("commentId") Long commentId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        VideoCommentLikeResponse response = videoInteractionService.unlikeComment(userId, videoId, commentId);
        return ResponseEntity.ok(ApiResponse.ok("Video comment unliked", response));
    }
}
