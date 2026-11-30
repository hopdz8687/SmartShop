package com.smartshop.modules.payment.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.payment.dto.AdminReconcileTransactionRequest;
import com.smartshop.modules.payment.dto.AdminReconciliationDetailResponse;
import com.smartshop.modules.payment.dto.AdminReconciliationSummaryResponse;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.service.AdminPaymentReconciliationService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/payments")
public class AdminPaymentReconciliationController {

    private final AdminPaymentReconciliationService reconciliationService;

    public AdminPaymentReconciliationController(AdminPaymentReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @GetMapping("/reconciliation")
    public ResponseEntity<ApiResponse<Page<AdminReconciliationSummaryResponse>>> listTransactions(
        @RequestParam(required = false) PaymentTransactionStatus status,
        @RequestParam(required = false) Long orderId,
        @RequestParam(required = false) String keyword,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<AdminReconciliationSummaryResponse> page = reconciliationService.listTransactions(
            status, orderId, keyword, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Payment reconciliation transactions retrieved", page));
    }

    @GetMapping("/transactions/{id}")
    public ResponseEntity<ApiResponse<AdminReconciliationDetailResponse>> getTransactionDetail(@PathVariable Long id) {
        AdminReconciliationDetailResponse detail = reconciliationService.getTransactionDetail(id);
        return ResponseEntity.ok(ApiResponse.ok("Payment transaction detail retrieved", detail));
    }

    @PutMapping("/transactions/{id}/reconcile")
    public ResponseEntity<ApiResponse<AdminReconciliationDetailResponse>> reconcileTransaction(
        @PathVariable Long id,
        @Valid @RequestBody AdminReconcileTransactionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        AdminReconciliationDetailResponse detail = reconciliationService.reconcileTransaction(
            id, currentUser.getUserId(), request
        );
        return ResponseEntity.ok(ApiResponse.ok("Payment transaction reconciled", detail));
    }
}
