package com.smartshop.modules.user.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.user.dto.AdminResetPasswordRequest;
import com.smartshop.modules.user.dto.AdminUpdateUserRequest;
import com.smartshop.modules.user.dto.AdminUserResponse;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.service.AdminUserService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminUserResponse>>> listUsers(
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String role,
        @RequestParam(required = false) UserStatus status,
        @RequestParam(defaultValue = "false") boolean includeDeleted,
        @RequestParam(defaultValue = "false") boolean deletedOnly,
        @PageableDefault(size = 20, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<AdminUserResponse> users = adminUserService.getUsers(
            keyword,
            role,
            status,
            includeDeleted,
            deletedOnly,
            pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Users retrieved", users));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<AdminUserResponse>> getUserDetail(@PathVariable Long userId) {
        AdminUserResponse user = adminUserService.getUserDetail(userId);
        return ResponseEntity.ok(ApiResponse.ok("User retrieved", user));
    }

    @PatchMapping("/{userId}")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateUser(
        @PathVariable Long userId,
        @Valid @RequestBody AdminUpdateUserRequest request
    ) {
        AdminUserResponse updated = adminUserService.updateUser(userId, request);
        return ResponseEntity.ok(ApiResponse.ok("User updated", updated));
    }

    @PatchMapping("/{userId}/password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
        @PathVariable Long userId,
        @Valid @RequestBody AdminResetPasswordRequest request
    ) {
        adminUserService.resetPassword(userId, request);
        return ResponseEntity.ok(ApiResponse.ok("Password reset successfully", null));
    }

    @PatchMapping("/{userId}/lock")
    public ResponseEntity<ApiResponse<AdminUserResponse>> lockUser(
        @PathVariable Long userId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        AdminUserResponse updated = adminUserService.lockUser(currentUser.getUserId(), userId);
        return ResponseEntity.ok(ApiResponse.ok("User locked", updated));
    }

    @PatchMapping("/{userId}/unlock")
    public ResponseEntity<ApiResponse<AdminUserResponse>> unlockUser(@PathVariable Long userId) {
        AdminUserResponse updated = adminUserService.unlockUser(userId);
        return ResponseEntity.ok(ApiResponse.ok("User unlocked", updated));
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<ApiResponse<AdminUserResponse>> softDeleteUser(
        @PathVariable Long userId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        AdminUserResponse deleted = adminUserService.softDeleteUser(currentUser.getUserId(), userId);
        return ResponseEntity.ok(ApiResponse.ok("User deleted", deleted));
    }
}
