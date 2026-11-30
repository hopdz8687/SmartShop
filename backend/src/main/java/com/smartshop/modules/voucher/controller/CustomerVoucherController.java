package com.smartshop.modules.voucher.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.voucher.dto.PublicVoucherResponse;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.service.VoucherService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vouchers")
public class CustomerVoucherController {

    private final VoucherService voucherService;

    public CustomerVoucherController(VoucherService voucherService) {
        this.voucherService = voucherService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<PublicVoucherResponse>>> listAvailableVouchers(
        @RequestParam(required = false) VoucherScopeType scopeType,
        @RequestParam(required = false) Long storeId,
        @PageableDefault(size = 20) Pageable pageable
    ) {
        Page<PublicVoucherResponse> page = voucherService.listPublicAvailableVouchers(scopeType, storeId, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Available vouchers retrieved", page));
    }

    @GetMapping("/{code}")
    public ResponseEntity<ApiResponse<PublicVoucherResponse>> getPublicVoucherByCode(@PathVariable String code) {
        PublicVoucherResponse voucher = voucherService.getPublicVoucherByCode(code);
        return ResponseEntity.ok(ApiResponse.ok("Voucher retrieved", voucher));
    }
}
