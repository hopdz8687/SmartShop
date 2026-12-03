package com.smartshop.modules.user.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.user.dto.ChangePasswordRequest;
import com.smartshop.modules.user.dto.UpdateAvatarRequest;
import com.smartshop.modules.user.dto.UpdateProfileRequest;
import com.smartshop.modules.user.dto.UserResponse;
import com.smartshop.modules.user.service.UserService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> getCurrentUser(
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        UserResponse response = userService.getCurrentUser(currentUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("Current user retrieved", response));
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> updateProfile(
        @Valid @RequestBody UpdateProfileRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        UserResponse response = userService.updateProfile(currentUser.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Profile updated successfully", response));
    }

    @PutMapping("/me/avatar")
    public ResponseEntity<ApiResponse<UserResponse>> updateAvatar(
        @Valid @RequestBody UpdateAvatarRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        UserResponse response = userService.updateAvatar(currentUser.getUserId(), request.getMediaId());
        return ResponseEntity.ok(ApiResponse.ok("Avatar updated successfully", response));
    }

    @PutMapping("/me/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
        @Valid @RequestBody ChangePasswordRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        userService.changePassword(currentUser.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Password changed successfully", null));
    }
}
