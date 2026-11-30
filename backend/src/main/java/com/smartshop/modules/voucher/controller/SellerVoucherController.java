package com.smartshop.modules.voucher.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.voucher.dto.VoucherCreateRequest;
import com.smartshop.modules.voucher.dto.VoucherManageResponse;
import com.smartshop.modules.voucher.dto.VoucherStatusUpdateRequest;
import com.smartshop.modules.voucher.dto.VoucherUpdateRequest;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import com.smartshop.modules.voucher.service.VoucherService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/vouchers")
public class SellerVoucherController {

    private final VoucherService voucherService;

    public SellerVoucherController(VoucherService voucherService) {
        this.voucherService = voucherService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<VoucherManageResponse>>> listMyStoreVouchers(
        @AuthenticationPrincipal CustomUserDetails currentUser,
        @RequestParam(required = false) VoucherStatus status,
        @RequestParam(required = false) String keyword,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<VoucherManageResponse> page = voucherService.listSellerVouchers(
            currentUser.getUserId(), status, keyword, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller vouchers retrieved", page));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<VoucherManageResponse>> getMyStoreVoucher(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        VoucherManageResponse detail = voucherService.getSellerVoucher(currentUser.getUserId(), id);
        return ResponseEntity.ok(ApiResponse.ok("Voucher retrieved", detail));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<VoucherManageResponse>> createMyStoreVoucher(
        @Valid @RequestBody VoucherCreateRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        VoucherManageResponse created = voucherService.createSellerVoucher(currentUser.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Shop voucher created", created));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<VoucherManageResponse>> updateMyStoreVoucher(
        @PathVariable Long id,
        @Valid @RequestBody VoucherUpdateRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        VoucherManageResponse updated = voucherService.updateSellerVoucher(currentUser.getUserId(), id, request);
        return ResponseEntity.ok(ApiResponse.ok("Shop voucher updated", updated));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<VoucherManageResponse>> updateMyStoreVoucherStatus(
        @PathVariable Long id,
        @Valid @RequestBody VoucherStatusUpdateRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        VoucherManageResponse updated = voucherService.updateSellerVoucherStatus(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Shop voucher status updated", updated));
    }
}
