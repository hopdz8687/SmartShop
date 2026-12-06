package com.smartshop.modules.user.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.user.dto.ConfirmEmailChangeRequest;
import com.smartshop.modules.user.dto.CreateEmailChangeRequest;
import com.smartshop.modules.user.dto.EmailChangeStatusResponse;
import com.smartshop.modules.user.service.EmailChangeService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account/email-change")
public class EmailChangeController {

    private final EmailChangeService emailChangeService;

    public EmailChangeController(EmailChangeService emailChangeService) {
        this.emailChangeService = emailChangeService;
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<EmailChangeStatusResponse>> getStatus(
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        EmailChangeStatusResponse response = emailChangeService.getEmailChangeStatus(currentUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("Email change status retrieved", response));
    }

    @PostMapping("/request")
    public ResponseEntity<ApiResponse<EmailChangeStatusResponse>> requestEmailChange(
        @Valid @RequestBody CreateEmailChangeRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        EmailChangeStatusResponse response = emailChangeService.requestEmailChange(
            currentUser.getUserId(),
            request
        );
        return ResponseEntity.ok(
            ApiResponse.ok("Email change verification link will be sent to the new email", response)
        );
    }

    @PostMapping("/confirm")
    public ResponseEntity<ApiResponse<Void>> confirmEmailChange(
        @Valid @RequestBody ConfirmEmailChangeRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        emailChangeService.confirmEmailChange(currentUser.getUserId(), request);
        return ResponseEntity.ok(
            ApiResponse.ok("Email changed successfully. Please sign in again with your new email.", null)
        );
    }

    @DeleteMapping("/request")
    public ResponseEntity<ApiResponse<Void>> cancelEmailChange(
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        emailChangeService.cancelPendingEmailChange(currentUser.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("Email change request cancelled", null));
    }
}
