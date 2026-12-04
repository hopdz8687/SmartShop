package com.smartshop.modules.social.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.social.dto.PutSocialReactionRequest;
import com.smartshop.modules.social.dto.SocialReactionSummaryResponse;
import com.smartshop.modules.social.service.SocialReactionService;
import com.smartshop.security.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/social")
public class SocialInteractionController {

    private final SocialReactionService socialReactionService;

    public SocialInteractionController(SocialReactionService socialReactionService) {
        this.socialReactionService = socialReactionService;
    }

    @PutMapping("/posts/{postId}/reaction")
    public ResponseEntity<ApiResponse<SocialReactionSummaryResponse>> putReaction(
        @PathVariable("postId") Long postId,
        @RequestBody(required = false) PutSocialReactionRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialReactionSummaryResponse response = socialReactionService.putReaction(actorUserId, postId, request);
        return ResponseEntity.ok(ApiResponse.ok("Reaction updated", response));
    }

    @DeleteMapping("/posts/{postId}/reaction")
    public ResponseEntity<ApiResponse<SocialReactionSummaryResponse>> deleteReaction(
        @PathVariable("postId") Long postId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long actorUserId = currentUser != null ? currentUser.getUserId() : null;
        SocialReactionSummaryResponse response = socialReactionService.deleteReaction(actorUserId, postId);
        return ResponseEntity.ok(ApiResponse.ok("Reaction removed", response));
    }
}
