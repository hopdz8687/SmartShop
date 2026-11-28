package com.smartshop.modules.order.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.order.dto.MarkPaymentPaidRequest;
import com.smartshop.modules.order.dto.PaymentResponse;
import com.smartshop.modules.order.service.PaymentService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/payments")
public class AdminPaymentController {

    private final PaymentService paymentService;

    public AdminPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PutMapping("/{id}/mark-paid")
    public ResponseEntity<ApiResponse<PaymentResponse>> markPaid(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) MarkPaymentPaidRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        PaymentResponse response = paymentService.markCodPaymentPaid(
            id, currentUser.getUserId(), request
        );
        return ResponseEntity.ok(ApiResponse.ok("COD payment marked as paid", response));
    }
}
