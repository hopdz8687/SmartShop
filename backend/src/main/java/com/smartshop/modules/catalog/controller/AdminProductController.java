package com.smartshop.modules.catalog.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.catalog.dto.AdminProductActionRequest;
import com.smartshop.modules.catalog.dto.AdminProductDetailResponse;
import com.smartshop.modules.catalog.dto.AdminProductPriorityResponse;
import com.smartshop.modules.catalog.dto.AdminProductSummaryResponse;
import com.smartshop.modules.catalog.dto.ProductModerationLogResponse;
import com.smartshop.modules.catalog.dto.UpdateProductPriorityRequest;
import com.smartshop.modules.catalog.dto.UpdateProductStatusRequest;
import com.smartshop.modules.catalog.entity.ProductModerationAction;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.service.AdminProductService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/products")
@PreAuthorize("hasRole('ADMIN')")
public class AdminProductController {

    private final AdminProductService adminProductService;

    public AdminProductController(AdminProductService adminProductService) {
        this.adminProductService = adminProductService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminProductSummaryResponse>>> listAll(
        @RequestParam(required = false) ProductStatus status,
        @RequestParam(required = false) Long storeId,
        @RequestParam(required = false) Long categoryId,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) Boolean includeDeleted,
        @RequestParam(required = false) Boolean deletedOnly,
        @RequestParam(required = false) Boolean pinnedOnly,
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer size,
        @RequestParam(required = false) String sort,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<AdminProductSummaryResponse> result = adminProductService.listProducts(
            adminUserId,
            status,
            storeId,
            categoryId,
            keyword,
            includeDeleted,
            deletedOnly,
            pinnedOnly,
            page,
            size,
            sort
        );
        return ResponseEntity.ok(ApiResponse.ok("Products retrieved", result));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> getDetail(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminProductDetailResponse detail = adminProductService.getProductDetail(adminUserId, id);
        return ResponseEntity.ok(ApiResponse.ok("Product detail retrieved", detail));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<ApiResponse<AdminProductDetailResponse>> updateStatus(
        @PathVariable Long id,
        @Valid @RequestBody UpdateProductStatusRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminProductDetailResponse updated = adminProductService.updateProductStatus(
            adminUserId,
            id,
            request.getStatus(),
            request.getReason()
        );
        return ResponseEntity.ok(ApiResponse.ok("Product status updated", updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<ProductModerationLogResponse>> deleteProduct(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) AdminProductActionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        ProductModerationLogResponse log = adminProductService.deleteProduct(
            adminUserId,
            id,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Product soft-deleted by admin", log));
    }

    @PutMapping("/{id}/priority")
    public ResponseEntity<ApiResponse<AdminProductPriorityResponse>> updatePriority(
        @PathVariable Long id,
        @Valid @RequestBody UpdateProductPriorityRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminProductPriorityResponse updated = adminProductService.updateProductPriority(adminUserId, id, request);
        return ResponseEntity.ok(ApiResponse.ok("Product priority updated", updated));
    }

    @PostMapping("/{id}/priority/reset")
    public ResponseEntity<ApiResponse<AdminProductPriorityResponse>> resetPriority(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) AdminProductActionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        AdminProductPriorityResponse updated = adminProductService.resetProductPriority(
            adminUserId,
            id,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Product priority reset", updated));
    }

    @GetMapping("/moderation-logs")
    public ResponseEntity<ApiResponse<Page<ProductModerationLogResponse>>> getModerationLogs(
        @RequestParam(required = false) Long productId,
        @RequestParam(required = false) Long actorUserId,
        @RequestParam(required = false) ProductModerationAction action,
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        Page<ProductModerationLogResponse> logs = adminProductService.getModerationLogs(
            adminUserId,
            productId,
            actorUserId,
            action,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Product moderation logs retrieved", logs));
    }
}
