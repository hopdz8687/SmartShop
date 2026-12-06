package com.smartshop.modules.profile.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.profile.dto.PublicUserProfileResponse;
import com.smartshop.modules.profile.service.ProfileService;
import com.smartshop.security.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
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
}
