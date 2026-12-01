package com.smartshop.modules.returns.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.media.dto.ReturnEvidenceMediaResponse;
import com.smartshop.modules.media.service.MediaAccessService;
import com.smartshop.modules.media.service.MediaAccessService.ReturnAccessScope;
import com.smartshop.modules.returns.dto.ConfirmRefundRequest;
import com.smartshop.modules.returns.dto.ReceiveReturnRequest;
import com.smartshop.modules.returns.dto.ResolveDisputeRequest;
import com.smartshop.modules.returns.dto.ReturnRequestResponse;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.service.ReturnService;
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
@RequestMapping("/api/v1/admin/returns")
public class AdminReturnController {

    private final ReturnService returnService;
    private final MediaAccessService mediaAccessService;

    public AdminReturnController(ReturnService returnService, MediaAccessService mediaAccessService) {
        this.returnService = returnService;
        this.mediaAccessService = mediaAccessService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ReturnRequestResponse>>> listAllReturns(
        @RequestParam(required = false) ReturnRequestStatus status,
        @RequestParam(required = false) String keyword,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<ReturnRequestResponse> page = returnService.getAllReturnRequestsForAdmin(
            status, keyword, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Admin return requests retrieved", page));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> getReturnDetail(@PathVariable Long id) {
        ReturnRequestResponse detail = returnService.getReturnRequestDetailForAdmin(id);
        return ResponseEntity.ok(ApiResponse.ok("Return request retrieved", detail));
    }

    @PutMapping("/{id}/resolve-dispute")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> resolveDispute(
        @PathVariable Long id,
        @Valid @RequestBody ResolveDisputeRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse resolved = returnService.resolveDisputeByAdmin(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Return dispute resolved", resolved));
    }

    @PutMapping("/{id}/receive")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> receiveReturnOverride(
        @PathVariable Long id,
        @Valid @RequestBody ReceiveReturnRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse received = returnService.receiveReturnByAdmin(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Return receipt confirmed by Admin", received));
    }

    @PutMapping("/{id}/refund")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> confirmRefund(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) ConfirmRefundRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse refunded = returnService.confirmRefundByAdmin(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Refund confirmed", refunded));
    }

    @GetMapping("/{id}/evidence-media")
    public ResponseEntity<ApiResponse<java.util.List<ReturnEvidenceMediaResponse>>> listReturnEvidenceMedia(
        @PathVariable Long id
    ) {
        java.util.List<ReturnEvidenceMediaResponse> evidence = mediaAccessService.listReturnEvidenceMedia(
            id,
            null,
            ReturnAccessScope.ADMIN
        );
        return ResponseEntity.ok(ApiResponse.ok("Return evidence media retrieved", evidence));
    }
}
