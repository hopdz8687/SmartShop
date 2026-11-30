package com.smartshop.modules.payment.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.payment.dto.VnPayCreatePaymentRequest;
import com.smartshop.modules.payment.dto.VnPayCreatePaymentResponse;
import com.smartshop.modules.payment.dto.VnPayIpnResponse;
import com.smartshop.modules.payment.dto.VnPayReturnVerifyResponse;
import com.smartshop.modules.payment.service.VnPayService;
import com.smartshop.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments/vnpay")
public class VnPayController {

    private static final Logger log = LoggerFactory.getLogger(VnPayController.class);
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
        VnPayCreatePaymentResponse response = vnPayService.createPayment(
            currentUser.getUserId(),
            request,
            servletRequest.getRemoteAddr()
        );
        return ResponseEntity.ok(ApiResponse.ok("VNPay payment URL created", response));
    }

    @PostMapping("/retry")
    public ResponseEntity<ApiResponse<VnPayCreatePaymentResponse>> retryPayment(
        @Valid @RequestBody VnPayCreatePaymentRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser,
        HttpServletRequest servletRequest
    ) {
        VnPayCreatePaymentResponse response = vnPayService.retryPayment(
            currentUser.getUserId(),
            request,
            servletRequest.getRemoteAddr()
        );
        return ResponseEntity.ok(ApiResponse.ok("VNPay payment retry URL created", response));
    }

    @GetMapping("/ipn")
    public ResponseEntity<VnPayIpnResponse> handleIpn(@RequestParam Map<String, String> params) {
        try {
            return ResponseEntity.ok(vnPayService.handleIpn(params));
        } catch (RuntimeException ex) {
            log.error("Unexpected error processing VNPay IPN for txnRef={}", params.get("vnp_TxnRef"), ex);
            return ResponseEntity.ok(new VnPayIpnResponse("99", "Unknown error"));
        }
    }

    @GetMapping("/return-verify")
    public ResponseEntity<ApiResponse<VnPayReturnVerifyResponse>> verifyReturn(
        @RequestParam Map<String, String> params,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        VnPayReturnVerifyResponse response = vnPayService.verifyReturn(currentUser.getUserId(), params);
        return ResponseEntity.ok(ApiResponse.ok("VNPay return verified", response));
    }
}
