package com.smartshop.modules.profile.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.profile.dto.PublicUserProfileResponse;
import com.smartshop.modules.profile.dto.UserFollowListItemResponse;
import com.smartshop.modules.profile.dto.UserFollowStatusResponse;
import com.smartshop.modules.profile.service.ProfileService;
import com.smartshop.security.CustomUserDetails;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/{userId:\\d+}/profile")
    public ResponseEntity<ApiResponse<PublicUserProfileResponse>> getPublicProfile(
        @PathVariable("userId") Long userId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        boolean viewerHasChatRole = currentUser != null && currentUser.getAuthorities().stream()
            .anyMatch(a ->
                "ROLE_CUSTOMER".equals(a.getAuthority())
                    || "ROLE_SELLER".equals(a.getAuthority())
                    || "ROLE_ADMIN".equals(a.getAuthority())
            );
        PublicUserProfileResponse response = profileService.getPublicProfile(
            userId,
            viewerUserId,
            viewerHasChatRole
        );
        return ResponseEntity.ok(ApiResponse.ok("Public profile retrieved", response));
    }

    @PostMapping("/{userId:\\d+}/follow")
    public ResponseEntity<ApiResponse<UserFollowStatusResponse>> followUser(
        @PathVariable("userId") Long userId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        UserFollowStatusResponse response = profileService.followUser(actorUserId, userId);
        return ResponseEntity.ok(ApiResponse.ok("Followed user", response));
    }

    @DeleteMapping("/{userId:\\d+}/follow")
    public ResponseEntity<ApiResponse<UserFollowStatusResponse>> unfollowUser(
        @PathVariable("userId") Long userId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        UserFollowStatusResponse response = profileService.unfollowUser(actorUserId, userId);
        return ResponseEntity.ok(ApiResponse.ok("Unfollowed user", response));
    }

    @GetMapping("/{userId:\\d+}/followers")
    public ResponseEntity<ApiResponse<Page<UserFollowListItemResponse>>> getFollowers(
        @PathVariable("userId") Long userId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<UserFollowListItemResponse> response = profileService.getFollowers(userId, viewerUserId, page, size);
        return ResponseEntity.ok(ApiResponse.ok("Followers retrieved", response));
    }

    @GetMapping("/{userId:\\d+}/following")
    public ResponseEntity<ApiResponse<Page<UserFollowListItemResponse>>> getFollowing(
        @PathVariable("userId") Long userId,
        @RequestParam(value = "page", required = false) Integer page,
        @RequestParam(value = "size", required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long viewerUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<UserFollowListItemResponse> response = profileService.getFollowing(userId, viewerUserId, page, size);
        return ResponseEntity.ok(ApiResponse.ok("Following retrieved", response));
    }
}
