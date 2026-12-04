package com.smartshop.modules.social.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.social.dto.CreateSocialPostRequest;
import com.smartshop.modules.social.dto.SocialPostResponse;
import com.smartshop.modules.social.dto.UpdateSocialPostRequest;
import com.smartshop.modules.social.service.SocialPostService;
import com.smartshop.security.CustomUserDetails;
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
public class SocialPostController {

    private final SocialPostService socialPostService;

    public SocialPostController(SocialPostService socialPostService) {
        this.socialPostService = socialPostService;
    }

    @PostMapping("/posts")
    public ResponseEntity<ApiResponse<SocialPostResponse>> createPost(
        @RequestBody(required = false) CreateSocialPostRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialPostResponse created = socialPostService.createPost(actorUserId, request);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Post created successfully", created));
    }

    @PutMapping("/posts/{postId}")
    public ResponseEntity<ApiResponse<SocialPostResponse>> updatePost(
        @PathVariable("postId") Long postId,
        @RequestBody(required = false) UpdateSocialPostRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialPostResponse updated = socialPostService.updatePost(actorUserId, postId, request);
        return ResponseEntity.ok(ApiResponse.ok("Post updated successfully", updated));
    }

    @DeleteMapping("/posts/{postId}")
    public ResponseEntity<ApiResponse<Void>> deletePost(
        @PathVariable("postId") Long postId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        socialPostService.deletePost(actorUserId, postId);
        return ResponseEntity.ok(ApiResponse.ok("Post deleted successfully", null));
    }

    @GetMapping("/feed")
    public ResponseEntity<ApiResponse<Page<SocialPostResponse>>> getPublicFeed(
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @RequestParam(value = "sort", required = false) String sort,
        @RequestParam(value = "authorUserId", required = false) Long authorUserId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<SocialPostResponse> feed = socialPostService.getPublicFeed(page, size, sort, authorUserId, viewerUserId);
        return ResponseEntity.ok(ApiResponse.ok("Social feed retrieved", feed));
    }

    @GetMapping("/posts/me")
    public ResponseEntity<ApiResponse<Page<SocialPostResponse>>> getMyPosts(
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<SocialPostResponse> posts = socialPostService.getMyPosts(actorUserId, page, size);
        return ResponseEntity.ok(ApiResponse.ok("My posts retrieved", posts));
    }

    @GetMapping("/posts/{postId}")
    public ResponseEntity<ApiResponse<SocialPostResponse>> getPublicPostDetail(
        @PathVariable("postId") Long postId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialPostResponse detail = socialPostService.getPublicPostDetail(postId, viewerUserId);
        return ResponseEntity.ok(ApiResponse.ok("Post detail retrieved", detail));
    }
}
