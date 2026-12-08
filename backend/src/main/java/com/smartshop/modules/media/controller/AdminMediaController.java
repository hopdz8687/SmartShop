package com.smartshop.modules.media.controller;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.media.dto.AdminMediaDetailResponse;
import com.smartshop.modules.media.dto.AdminMediaItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxRetryResponse;
import com.smartshop.modules.media.dto.AdminMediaStatsResponse;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.service.AdminMediaService;
import com.smartshop.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/media")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMediaController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 150;

    private static final Set<String> ALLOWED_MEDIA_SORT_FIELDS = Set.of(
        "id",
        "createdAt",
        "updatedAt",
        "sizeBytes",
        "status",
        "purpose",
        "mediaType",
        "visibility"
    );

    private static final Set<String> ALLOWED_OUTBOX_SORT_FIELDS = Set.of(
        "id",
        "createdAt",
        "updatedAt",
        "nextRetryAt",
        "retryCount",
        "status"
    );

    private final AdminMediaService adminMediaService;

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<AdminMediaStatsResponse>> getStats() {
        AdminMediaStatsResponse stats = adminMediaService.getStats();
        return ResponseEntity.ok(ApiResponse.ok("Admin media stats retrieved", stats));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminMediaItemResponse>>> listMedia(
        @RequestParam(required = false) MediaStatus status,
        @RequestParam(required = false) MediaPurpose purpose,
        @RequestParam(required = false) MediaType mediaType,
        @RequestParam(required = false) MediaVisibility visibility,
        @RequestParam(required = false) Boolean snapshotProtected,
        @RequestParam(required = false) Long ownerUserId,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) String sort
    ) {
        if (ownerUserId != null && ownerUserId <= 0) {
            throw invalidParam("ownerUserId must be positive");
        }
        if (keyword != null && keyword.trim().length() > MAX_KEYWORD_LENGTH) {
            throw invalidParam("keyword must not exceed " + MAX_KEYWORD_LENGTH + " characters");
        }
        Pageable pageable = buildPageable(page, size, sort, ALLOWED_MEDIA_SORT_FIELDS);
        Page<AdminMediaItemResponse> result = adminMediaService.listMedia(
            status,
            purpose,
            mediaType,
            visibility,
            snapshotProtected,
            ownerUserId,
            keyword,
            pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Admin media list retrieved", result));
    }

    @GetMapping("/{mediaId}")
    public ResponseEntity<ApiResponse<AdminMediaDetailResponse>> getMediaDetail(@PathVariable Long mediaId) {
        if (mediaId == null || mediaId <= 0) {
            throw invalidParam("mediaId must be positive");
        }
        AdminMediaDetailResponse detail = adminMediaService.getMediaDetail(mediaId);
        return ResponseEntity.ok(ApiResponse.ok("Admin media detail retrieved", detail));
    }

    @GetMapping("/outbox")
    public ResponseEntity<ApiResponse<Page<AdminMediaOutboxItemResponse>>> listOutbox(
        @RequestParam(required = false) MediaDeleteOutboxStatus status,
        @RequestParam(required = false) Long mediaId,
        @RequestParam(required = false) Long outboxId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) String sort
    ) {
        if (mediaId != null && mediaId <= 0) {
            throw invalidParam("mediaId must be positive");
        }
        if (outboxId != null && outboxId <= 0) {
            throw invalidParam("outboxId must be positive");
        }
        Pageable pageable = buildPageable(page, size, sort, ALLOWED_OUTBOX_SORT_FIELDS);
        Page<AdminMediaOutboxItemResponse> result = adminMediaService.listOutbox(status, mediaId, outboxId, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Admin media outbox list retrieved", result));
    }

    @PostMapping("/outbox/{outboxId}/retry")
    public ResponseEntity<ApiResponse<AdminMediaOutboxRetryResponse>> retryOutbox(
        @PathVariable Long outboxId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        if (outboxId == null || outboxId <= 0) {
            throw invalidParam("outboxId must be positive");
        }
        Long adminUserId = currentUser != null ? currentUser.getUserId() : null;
        if (adminUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        AdminMediaOutboxRetryResponse response = adminMediaService.retryOutbox(adminUserId, outboxId);
        return ResponseEntity.ok(ApiResponse.ok("Admin media outbox retry processed", response));
    }

    private static Pageable buildPageable(int page, int size, String sort, Set<String> allowedFields) {
        if (page < 0) {
            throw invalidParam("page must be >= 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw invalidParam("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (sort == null || sort.isBlank()) {
            return PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        }

        String[] parts = sort.trim().split(",", -1);
        if (parts.length > 2) {
            throw invalidParam("Invalid sort format; expected 'field' or 'field,asc|desc'");
        }
        String property = parts[0].trim();
        if (!allowedFields.contains(property)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_SORT_FIELD",
                "Unsupported sort field: " + property
            );
        }

        Sort.Direction direction = Sort.Direction.DESC;
        if (parts.length == 2 && !parts[1].trim().isEmpty()) {
            String dirToken = parts[1].trim().toUpperCase(Locale.ROOT);
            if ("ASC".equals(dirToken)) {
                direction = Sort.Direction.ASC;
            } else if ("DESC".equals(dirToken)) {
                direction = Sort.Direction.DESC;
            } else {
                throw invalidParam("Invalid sort direction: " + parts[1].trim());
            }
        }

        Sort resolvedSort = "id".equals(property)
            ? Sort.by(new Sort.Order(direction, "id"))
            : Sort.by(new Sort.Order(direction, property), Sort.Order.desc("id"));
        return PageRequest.of(page, size, resolvedSort);
    }

    private static BusinessException invalidParam(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST_PARAMETER", message);
    }
}
