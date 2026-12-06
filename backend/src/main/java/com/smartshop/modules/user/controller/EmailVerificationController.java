package com.smartshop.modules.user.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.user.dto.ConfirmEmailVerificationRequest;
import com.smartshop.modules.user.dto.UserResponse;
import com.smartshop.modules.user.service.EmailVerificationService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account/email-verification")
public class EmailVerificationController {

    private final EmailVerificationService emailVerificationService;

    public EmailVerificationController(EmailVerificationService emailVerificationService) {
        this.emailVerificationService = emailVerificationService;
    }

    @PostMapping("/request")
    public ResponseEntity<ApiResponse<Void>> requestVerification(
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        emailVerificationService.requestVerification(currentUser.getUserId());
        return ResponseEntity.ok(
            ApiResponse.ok("Verification email request accepted", null)
        );
    }

    @PostMapping("/confirm")
    public ResponseEntity<ApiResponse<UserResponse>> confirmVerification(
        @Valid @RequestBody ConfirmEmailVerificationRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        UserResponse response = emailVerificationService.confirmVerification(
            currentUser.getUserId(),
            request
        );
        return ResponseEntity.ok(ApiResponse.ok("Email verified successfully", response));
    }
}
