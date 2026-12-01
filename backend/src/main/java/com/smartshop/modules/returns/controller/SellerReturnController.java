package com.smartshop.modules.returns.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.media.dto.ReturnEvidenceMediaResponse;
import com.smartshop.modules.media.service.MediaAccessService;
import com.smartshop.modules.media.service.MediaAccessService.ReturnAccessScope;
import com.smartshop.modules.returns.dto.ReceiveReturnRequest;
import com.smartshop.modules.returns.dto.RejectReturnRequest;
import com.smartshop.modules.returns.dto.ReturnActionNoteRequest;
import com.smartshop.modules.returns.dto.ReturnRequestResponse;
import com.smartshop.modules.returns.dto.ShipReturnRequest;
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
@RequestMapping("/api/v1/seller/returns")
public class SellerReturnController {

    private final ReturnService returnService;
    private final MediaAccessService mediaAccessService;

    public SellerReturnController(ReturnService returnService, MediaAccessService mediaAccessService) {
        this.returnService = returnService;
        this.mediaAccessService = mediaAccessService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<ReturnRequestResponse>>> listStoreReturns(
        @RequestParam(required = false) ReturnRequestStatus status,
        @AuthenticationPrincipal CustomUserDetails currentUser,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<ReturnRequestResponse> page = returnService.getSellerReturnRequests(
            currentUser.getUserId(), status, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller return requests retrieved", page));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> getStoreReturnDetail(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse detail = returnService.getSellerReturnRequestDetail(
            currentUser.getUserId(), id
        );
        return ResponseEntity.ok(ApiResponse.ok("Return request retrieved", detail));
    }

    @PutMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> approveReturn(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) ReturnActionNoteRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse approved = returnService.approveReturnRequest(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Return request approved", approved));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> rejectReturn(
        @PathVariable Long id,
        @Valid @RequestBody RejectReturnRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse rejected = returnService.rejectReturnRequest(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Return request rejected", rejected));
    }

    @PutMapping("/{id}/ship-return")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> shipReturn(
        @PathVariable Long id,
        @Valid @RequestBody ShipReturnRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse shipped = returnService.shipReturnBySeller(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Return shipment updated", shipped));
    }

    @PutMapping("/{id}/receive")
    public ResponseEntity<ApiResponse<ReturnRequestResponse>> receiveReturn(
        @PathVariable Long id,
        @Valid @RequestBody ReceiveReturnRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReturnRequestResponse received = returnService.receiveReturnBySeller(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Return receipt confirmed", received));
    }

    @GetMapping("/{id}/evidence-media")
    public ResponseEntity<ApiResponse<java.util.List<ReturnEvidenceMediaResponse>>> listStoreReturnEvidenceMedia(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        java.util.List<ReturnEvidenceMediaResponse> evidence = mediaAccessService.listReturnEvidenceMedia(
            id,
            currentUser.getUserId(),
            ReturnAccessScope.SELLER
        );
        return ResponseEntity.ok(ApiResponse.ok("Return evidence media retrieved", evidence));
    }
}
