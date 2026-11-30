package com.smartshop.modules.payment.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.payment.dto.VnPayCreatePaymentRequest;
import com.smartshop.modules.payment.dto.VnPayCreatePaymentResponse;
import com.smartshop.modules.payment.service.VnPayService;
import com.smartshop.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/vnpay")
public class VnPayController {

    private final VnPayService vnPayService;

    public VnPayController(VnPayService vnPayService) {
        this.vnPayService = vnPayService;
    }

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<VnPayCreatePaymentResponse>> createPayment(
        @Valid @RequestBody VnPayCreatePaymentRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser,
        HttpServletRequest servletRequest
    ) {
        String forwardedFor = servletRequest.getHeader("X-Forwarded-For");
        String clientIp = (forwardedFor != null && !forwardedFor.isBlank())
            ? forwardedFor
            : servletRequest.getRemoteAddr();
        VnPayCreatePaymentResponse response = vnPayService.createPayment(
            currentUser.getUserId(),
            request,
            clientIp
        );
        return ResponseEntity.ok(ApiResponse.ok("VNPay payment URL created", response));
    }
}
