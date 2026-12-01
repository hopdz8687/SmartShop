package com.smartshop.modules.media.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.media.dto.MediaAccessUrlResponse;
import com.smartshop.modules.media.dto.MediaUploadResponse;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.service.MediaAccessService;
import com.smartshop.modules.media.service.MediaService;
import com.smartshop.security.CustomUserDetails;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/media")
public class MediaController {

    private final MediaService mediaService;
    private final MediaAccessService mediaAccessService;

    public MediaController(MediaService mediaService, MediaAccessService mediaAccessService) {
        this.mediaService = mediaService;
        this.mediaAccessService = mediaAccessService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<MediaUploadResponse>> uploadMedia(
        @RequestParam("file") MultipartFile file,
        @RequestParam("purpose") MediaPurpose purpose,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        MediaUploadResponse response = mediaService.uploadMedia(userId, file, purpose);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Media uploaded successfully", response));
    }

    @GetMapping("/{mediaId}/access-url")
    public ResponseEntity<ApiResponse<MediaAccessUrlResponse>> getAccessUrl(
        @PathVariable("mediaId") Long mediaId,
        @RequestParam(value = "ttlSeconds", required = false) Integer ttlSeconds,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long userId = currentUser != null ? currentUser.getUserId() : null;
        boolean isAdmin = currentUser != null && currentUser.getRoleNames().contains("ADMIN");
        MediaAccessUrlResponse response = mediaAccessService.generateReturnEvidenceAccessUrl(
            mediaId,
            userId,
            isAdmin,
            ttlSeconds
        );
        return ResponseEntity.ok(ApiResponse.ok("Signed access URL generated", response));
    }
}
