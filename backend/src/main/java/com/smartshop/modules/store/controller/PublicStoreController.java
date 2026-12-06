package com.smartshop.modules.store.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.store.dto.PublicStoreResponse;
import com.smartshop.modules.store.dto.StoreFollowStatusResponse;
import com.smartshop.modules.store.dto.StoreFollowerCountResponse;
import com.smartshop.modules.store.service.StoreFollowService;
import com.smartshop.modules.store.service.StoreService;
import com.smartshop.security.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/stores")
public class PublicStoreController {

    private final StoreService storeService;
    private final StoreFollowService storeFollowService;

    public PublicStoreController(StoreService storeService, StoreFollowService storeFollowService) {
        this.storeService = storeService;
        this.storeFollowService = storeFollowService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<PublicStoreResponse>> getStore(@PathVariable Long id) {
        PublicStoreResponse response = storeService.getPublicStore(id);
        return ResponseEntity.ok(ApiResponse.ok("Store retrieved", response));
    }

    @GetMapping("/{storeId}/followers/count")
    public ResponseEntity<ApiResponse<StoreFollowerCountResponse>> getFollowerCount(
        @PathVariable Long storeId
    ) {
        StoreFollowerCountResponse response = storeFollowService.getFollowerCount(storeId);
        return ResponseEntity.ok(ApiResponse.ok("Store follower count retrieved", response));
    }

    @GetMapping("/{storeId}/follow/status")
    public ResponseEntity<ApiResponse<StoreFollowStatusResponse>> getFollowStatus(
        @PathVariable Long storeId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        StoreFollowStatusResponse response = storeFollowService.getFollowStatus(actorUserId, storeId);
        return ResponseEntity.ok(ApiResponse.ok("Store follow status retrieved", response));
    }

    @PostMapping("/{storeId}/follow")
    public ResponseEntity<ApiResponse<StoreFollowStatusResponse>> followStore(
        @PathVariable Long storeId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        StoreFollowStatusResponse response = storeFollowService.followStore(actorUserId, storeId);
        return ResponseEntity.ok(ApiResponse.ok("Store followed", response));
    }

    @DeleteMapping("/{storeId}/follow")
    public ResponseEntity<ApiResponse<StoreFollowStatusResponse>> unfollowStore(
        @PathVariable Long storeId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        StoreFollowStatusResponse response = storeFollowService.unfollowStore(actorUserId, storeId);
        return ResponseEntity.ok(ApiResponse.ok("Store unfollowed", response));
    }
}
