package com.smartshop.modules.auth.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.auth.dto.AuthResponse;
import com.smartshop.modules.auth.dto.ForgotPasswordRequest;
import com.smartshop.modules.auth.dto.LoginRequest;
import com.smartshop.modules.auth.dto.RegisterRequest;
import com.smartshop.modules.auth.dto.ResetPasswordRequest;
import com.smartshop.modules.auth.dto.VerifyResetTokenResponse;
import com.smartshop.modules.auth.service.AuthService;
import com.smartshop.modules.auth.service.PasswordResetService;
import com.smartshop.modules.user.dto.UserResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    public AuthController(
        AuthService authService,
        PasswordResetService passwordResetService
    ) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(
        @Valid @RequestBody RegisterRequest request
    ) {
        UserResponse response = authService.register(request);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Registration successful", response));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
        @Valid @RequestBody LoginRequest request
    ) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }

    /**
     * Stateless JWT logout: instructs the client to discard its access token.
     * Server-side token revocation/blacklist is not implemented in MVP.
     */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout() {
        return ResponseEntity.ok(
            ApiResponse.ok("Logged out (stateless JWT: please discard the token on the client)", null)
        );
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
        @Valid @RequestBody ForgotPasswordRequest request,
        HttpServletRequest httpRequest
    ) {
        passwordResetService.requestPasswordReset(request, resolveClientIp(httpRequest));
        return ResponseEntity.ok(
            ApiResponse.ok(
                "If the email exists and is active, a password reset link has been sent.",
                null
            )
        );
    }

    @GetMapping("/reset-password/verify")
    public ResponseEntity<ApiResponse<VerifyResetTokenResponse>> verifyResetToken(
        @RequestParam(required = false) String token
    ) {
        VerifyResetTokenResponse response = passwordResetService.verifyResetToken(token);
        return ResponseEntity.ok(ApiResponse.ok("Reset token is valid", response));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
        @Valid @RequestBody ResetPasswordRequest request
    ) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.ok(
            ApiResponse.ok("Password has been reset successfully", null)
        );
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
