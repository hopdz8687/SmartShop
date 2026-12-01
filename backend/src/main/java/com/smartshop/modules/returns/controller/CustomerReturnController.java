package com.smartshop.modules.returns.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.media.dto.ReturnEvidenceMediaResponse;
import com.smartshop.modules.media.service.MediaAccessService;
import com.smartshop.modules.media.service.MediaAccessService.ReturnAccessScope;
import com.smartshop.modules.returns.dto.CreateReturnRequest;
import com.smartshop.modules.returns.dto.DisputeReturnRequest;
import com.smartshop.modules.returns.dto.ReturnRequestResponse;
import com.smartshop.modules.returns.service.ReturnService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CustomerReturnController {

    private final ReturnService returnService;
    private final MediaAccessService mediaAccessService;

    public CustomerReturnController(ReturnService returnService, MediaAccessService mediaAccessService) {
        this.returnService = returnService;
        this.mediaAccessService = mediaAccessService;
    }

    @PostMapping("/seller-orders/{sellerOrderId}/returns")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> createReturn(
        @PathVariable Long sellerOrderId,
        @Valid @RequestBody CreateReturnRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse created = returnService.createReturnRequest(
            currentUser.getUserId(), sellerOrderId, request
        );
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Return request created", created));
    }

    @GetMapping("/returns/my")
    public ResponseEntity<ApiResponse<Page<ReturnRequestResponse>>> listMyReturns(
        @AuthenticationPrincipal CustomUserDetails currentUser,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<ReturnRequestResponse> page = returnService.getMyReturnRequests(
            currentUser.getUserId(), pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Customer return requests retrieved", page));
    }

    @GetMapping("/returns/{id}")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> getMyReturnDetail(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse detail = returnService.getMyReturnRequestDetail(
            currentUser.getUserId(), id
        );
        return ResponseEntity.ok(ApiResponse.ok("Return request retrieved", detail));
    }

    @PutMapping("/returns/{id}/cancel")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> cancelReturn(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse cancelled = returnService.cancelReturnRequest(
            currentUser.getUserId(), id
        );
        return ResponseEntity.ok(ApiResponse.ok("Return request cancelled", cancelled));
    }

    @PutMapping("/returns/{id}/dispute")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> disputeReturn(
        @PathVariable Long id,
        @Valid @RequestBody DisputeReturnRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse disputed = returnService.disputeReturnRequest(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Return dispute submitted", disputed));
    }

    @GetMapping("/returns/{id}/evidence-media")
    public ResponseEntity<ApiResponse<java.util.List<ReturnEvidenceMediaResponse>>> listMyReturnEvidenceMedia(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        java.util.List<ReturnEvidenceMediaResponse> evidence = mediaAccessService.listReturnEvidenceMedia(
            id,
            currentUser.getUserId(),
            ReturnAccessScope.CUSTOMER
        );
        return ResponseEntity.ok(ApiResponse.ok("Return evidence media retrieved", evidence));
    }
}
