package com.smartshop.modules.media.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.dto.AdminMediaDetailResponse;
import com.smartshop.modules.media.dto.AdminMediaDetailResponse.AdminMediaLinkSummary;
import com.smartshop.modules.media.dto.AdminMediaDetailResponse.AdminMediaOutboxSummary;
import com.smartshop.modules.media.dto.AdminMediaDetailResponse.AdminMediaOwnerSummary;
import com.smartshop.modules.media.dto.AdminMediaItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxRetryResponse;
import com.smartshop.modules.media.dto.AdminMediaStatsResponse;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.user.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminMediaService {

    private static final Logger log = LoggerFactory.getLogger(AdminMediaService.class);
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MediaFileRepository mediaFileRepository;
    private final MediaDeleteOutboxRepository outboxRepository;
    private final MediaLinkRepository mediaLinkRepository;
    private final MediaReferenceSafetyService referenceSafetyService;
    private final Clock clock;

    @Autowired
    public AdminMediaService(
        MediaFileRepository mediaFileRepository,
        MediaDeleteOutboxRepository outboxRepository,
        MediaLinkRepository mediaLinkRepository,
        MediaReferenceSafetyService referenceSafetyService
    ) {
        this(
            mediaFileRepository,
            outboxRepository,
            mediaLinkRepository,
            referenceSafetyService,
            Clock.system(APP_ZONE)
        );
    }

    public AdminMediaService(
        MediaFileRepository mediaFileRepository,
        MediaDeleteOutboxRepository outboxRepository,
        MediaLinkRepository mediaLinkRepository,
        MediaReferenceSafetyService referenceSafetyService,
        Clock clock
    ) {
        this.mediaFileRepository = mediaFileRepository;
        this.outboxRepository = outboxRepository;
        this.mediaLinkRepository = mediaLinkRepository;
        this.referenceSafetyService = referenceSafetyService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminMediaStatsResponse getStats() {
        Map<MediaStatus, Long> countsByStatus = new EnumMap<>(MediaStatus.class);
        Map<MediaStatus, Long> bytesByStatus = new EnumMap<>(MediaStatus.class);
        for (MediaStatus status : MediaStatus.values()) {
            countsByStatus.put(status, 0L);
            bytesByStatus.put(status, 0L);
        }

        long totalFiles = 0L;
        long totalTrackedBytes = 0L;
        long activeTrackedBytes = 0L;

        for (MediaFileRepository.StatusStatsProjection row : mediaFileRepository.aggregateStatsByStatus()) {
            MediaStatus status = row.getStatus();
            long count = row.getFileCount();
            long bytes = row.getTotalBytes();
            countsByStatus.put(status, count);
            bytesByStatus.put(status, bytes);
            totalFiles += count;
            totalTrackedBytes += bytes;
            if (status != MediaStatus.DELETED) {
                activeTrackedBytes += bytes;
            }
        }

        Map<MediaType, Long> countsByMediaType = new EnumMap<>(MediaType.class);
        Map<MediaType, Long> bytesByMediaType = new EnumMap<>(MediaType.class);
        for (MediaType type : MediaType.values()) {
            countsByMediaType.put(type, 0L);
            bytesByMediaType.put(type, 0L);
        }
        for (MediaFileRepository.MediaTypeStatsProjection row : mediaFileRepository.aggregateStatsByMediaType()) {
            countsByMediaType.put(row.getMediaType(), row.getFileCount());
            bytesByMediaType.put(row.getMediaType(), row.getTotalBytes());
        }

        Map<MediaPurpose, Long> countsByPurpose = new EnumMap<>(MediaPurpose.class);
        for (MediaPurpose purpose : MediaPurpose.values()) {
            countsByPurpose.put(purpose, 0L);
        }
        for (MediaFileRepository.PurposeStatsProjection row : mediaFileRepository.aggregateStatsByPurpose()) {
            countsByPurpose.put(row.getPurpose(), row.getFileCount());
        }

        Map<MediaDeleteOutboxStatus, Long> outboxCountsByStatus = new EnumMap<>(MediaDeleteOutboxStatus.class);
        for (MediaDeleteOutboxStatus status : MediaDeleteOutboxStatus.values()) {
            outboxCountsByStatus.put(status, 0L);
        }
        for (MediaDeleteOutboxRepository.OutboxStatusCountProjection row : outboxRepository.aggregateCountsByStatus()) {
            outboxCountsByStatus.put(row.getStatus(), row.getEntryCount());
        }

        long snapshotProtectedCount = mediaFileRepository.countBySnapshotProtectedTrue();

        return new AdminMediaStatsResponse(
            totalFiles,
            totalTrackedBytes,
            activeTrackedBytes,
            snapshotProtectedCount,
            countsByStatus,
            bytesByStatus,
            countsByMediaType,
            bytesByMediaType,
            countsByPurpose,
            outboxCountsByStatus
        );
    }

    @Transactional(readOnly = true)
    public Page<AdminMediaItemResponse> listMedia(
        MediaStatus status,
        MediaPurpose purpose,
        MediaType mediaType,
        MediaVisibility visibility,
        Boolean snapshotProtected,
        Long ownerUserId,
        String keyword,
        Pageable pageable
    ) {
        String normalizedKeyword = trimToNull(keyword);
        Long keywordId = parsePositiveLongOrNull(normalizedKeyword);
        return mediaFileRepository.findForAdmin(
            status,
            purpose,
            mediaType,
            visibility,
            snapshotProtected,
            ownerUserId,
            keywordId,
            normalizedKeyword,
            pageable
        ).map(this::toItemResponse);
    }

    @Transactional(readOnly = true)
    public AdminMediaDetailResponse getMediaDetail(Long mediaId) {
        MediaFile media = mediaFileRepository.findWithOwnerById(mediaId)
            .orElseThrow(() -> new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media file not found"));

        List<AdminMediaLinkSummary> links = mediaLinkRepository.findByMediaIdOrderByIdAsc(mediaId).stream()
            .map(this::toLinkSummary)
            .toList();

        AdminMediaOutboxSummary outboxSummary = outboxRepository.findByMediaId(mediaId)
            .map(this::toOutboxSummary)
            .orElse(null);

        User owner = media.getOwner();
        AdminMediaOwnerSummary ownerSummary = owner != null
            ? new AdminMediaOwnerSummary(owner.getId(), owner.getEmail(), owner.getFullName())
            : null;

        return new AdminMediaDetailResponse(
            media.getId(),
            media.getPurpose(),
            media.getMediaType(),
            media.getVisibility(),
            media.getStorageKey(),
            media.getOriginalFilename(),
            media.getMimeType(),
            media.getSizeBytes(),
            media.getChecksumSha256(),
            media.getStatus(),
            media.getSnapshotProtected(),
            media.getCreatedAt(),
            media.getUpdatedAt(),
            media.getExpiresAt(),
            media.getDeletedAt(),
            ownerSummary,
            links,
            outboxSummary
        );
    }

    @Transactional(readOnly = true)
    public Page<AdminMediaOutboxItemResponse> listOutbox(
        MediaDeleteOutboxStatus status,
        Long mediaId,
        Long outboxId,
        Pageable pageable
    ) {
        return outboxRepository.findForAdmin(status, mediaId, outboxId, pageable)
            .map(this::toOutboxItemResponse);
    }

    @Transactional
    public AdminMediaOutboxRetryResponse retryOutbox(Long adminUserId, Long outboxId) {
        LocalDateTime now = LocalDateTime.now(clock);
        boolean[] rejectedLogged = {false};

        // 1. Non-locking initial read to resolve mediaId and fast-fail invalid requests
        MediaDeleteOutbox initialOutbox = outboxRepository.findById(outboxId).orElse(null);
        if (initialOutbox == null) {
            logRejected(adminUserId, outboxId, null, null, now, "OUTBOX_NOT_FOUND");
            throw new ResourceNotFoundException("OUTBOX_NOT_FOUND", "Media delete outbox not found");
        }

        Long mediaId = initialOutbox.getMedia().getId();
        if (initialOutbox.getStatus() != MediaDeleteOutboxStatus.FAILED) {
            logRejected(adminUserId, outboxId, mediaId, initialOutbox.getStatus(), now, "OUTBOX_INVALID_STATUS");
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "OUTBOX_INVALID_STATUS",
                "Only FAILED outbox entries can be retried; current status is " + initialOutbox.getStatus()
            );
        }

        registerRollbackAuditIfUnexpectedError(adminUserId, outboxId, mediaId, initialOutbox.getStatus(), now, rejectedLogged);

        // 2. Lock MediaFile FIRST (standardized lock order: media_files -> media_delete_outbox)
        List<MediaFile> lockedMedia = mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(List.of(mediaId));
        if (lockedMedia.isEmpty()) {
            rejectedLogged[0] = true;
            logRejected(adminUserId, outboxId, mediaId, initialOutbox.getStatus(), now, "MEDIA_NOT_FOUND");
            throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "MediaFile record not found");
        }
        MediaFile media = lockedMedia.get(0);

        // 3. Lock Outbox SECOND and re-verify FAILED inside the transaction
        MediaDeleteOutbox outbox = outboxRepository.lockByIdForUpdate(outboxId).orElse(null);
        if (outbox == null) {
            rejectedLogged[0] = true;
            logRejected(adminUserId, outboxId, mediaId, null, now, "OUTBOX_NOT_FOUND");
            throw new ResourceNotFoundException("OUTBOX_NOT_FOUND", "Media delete outbox not found");
        }

        MediaDeleteOutboxStatus previousStatus = outbox.getStatus();
        if (previousStatus != MediaDeleteOutboxStatus.FAILED) {
            rejectedLogged[0] = true;
            logRejected(adminUserId, outboxId, mediaId, previousStatus, now, "OUTBOX_INVALID_STATUS");
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "OUTBOX_INVALID_STATUS",
                "Only FAILED outbox entries can be retried; current status is " + previousStatus
            );
        }

        // 4. Pre-Delete Verification Gate before allowing requeue
        MediaReferenceSafetyService.PreDeleteVerificationResult verification =
            referenceSafetyService.verifyBeforePhysicalDelete(media);

        switch (verification.outcome()) {
            case REATTACHED_ACTIVE -> {
                media.setStatus(MediaStatus.ATTACHED);
                media.setExpiresAt(null);
                media.setUploadToken(null);
                mediaFileRepository.saveAndFlush(media);

                outbox.setStatus(MediaDeleteOutboxStatus.DONE);
                outbox.setClaimToken(null);
                outbox.setLockedUntil(null);
                outbox.setLockedBy(null);
                outbox.setLastError(null);
                outboxRepository.saveAndFlush(outbox);

                registerSuccessAuditAfterCommit(
                    adminUserId, outboxId, mediaId, previousStatus, MediaDeleteOutboxStatus.DONE,
                    now, "CANCELLED_REATTACHED", verification.reason()
                );
                return new AdminMediaOutboxRetryResponse(
                    outboxId,
                    mediaId,
                    previousStatus,
                    MediaDeleteOutboxStatus.DONE,
                    outbox.getRetryCount(),
                    "Cancelled: " + verification.reason()
                );
            }
            case RETAIN_SNAPSHOT -> {
                media.setSnapshotProtected(Boolean.TRUE);
                media.setStatus(MediaStatus.RETAINED);
                media.setExpiresAt(null);
                media.setUploadToken(null);
                mediaFileRepository.saveAndFlush(media);

                outbox.setStatus(MediaDeleteOutboxStatus.DONE);
                outbox.setClaimToken(null);
                outbox.setLockedUntil(null);
                outbox.setLockedBy(null);
                outbox.setLastError(null);
                outboxRepository.saveAndFlush(outbox);

                registerSuccessAuditAfterCommit(
                    adminUserId, outboxId, mediaId, previousStatus, MediaDeleteOutboxStatus.DONE,
                    now, "CANCELLED_RETAINED", verification.reason()
                );
                return new AdminMediaOutboxRetryResponse(
                    outboxId,
                    mediaId,
                    previousStatus,
                    MediaDeleteOutboxStatus.DONE,
                    outbox.getRetryCount(),
                    "Cancelled: " + verification.reason()
                );
            }
            case ABORT_REFERENCED -> {
                rejectedLogged[0] = true;
                logRejected(
                    adminUserId,
                    outboxId,
                    mediaId,
                    previousStatus,
                    now,
                    "MEDIA_STILL_REFERENCED: " + verification.reason()
                );
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "MEDIA_STILL_REFERENCED",
                    "Cannot retry delete: " + verification.reason()
                );
            }
            case SAFE_TO_DELETE -> {
                int updated = outboxRepository.requeueFailedIfFailed(outboxId, now);
                if (updated != 1) {
                    rejectedLogged[0] = true;
                    logRejected(
                        adminUserId,
                        outboxId,
                        mediaId,
                        previousStatus,
                        now,
                        "OUTBOX_INVALID_STATUS: conditional requeue updated 0 rows"
                    );
                    throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "OUTBOX_INVALID_STATUS",
                        "Outbox entry is no longer in FAILED status"
                    );
                }

                registerSuccessAuditAfterCommit(
                    adminUserId, outboxId, mediaId, previousStatus, MediaDeleteOutboxStatus.PENDING,
                    now, "REQUEUED", "Requeued for physical deletion"
                );
                return new AdminMediaOutboxRetryResponse(
                    outboxId,
                    mediaId,
                    previousStatus,
                    MediaDeleteOutboxStatus.PENDING,
                    0,
                    "Requeued for physical deletion"
                );
            }
        }

        throw new IllegalStateException("Unhandled Pre-Delete Verification outcome: " + verification.outcome());
    }

    private void registerRollbackAuditIfUnexpectedError(
        Long adminUserId,
        Long outboxId,
        Long mediaId,
        MediaDeleteOutboxStatus previousStatus,
        LocalDateTime timestamp,
        boolean[] rejectedLogged
    ) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED && !rejectedLogged[0]) {
                    log.error(
                        "ADMIN_MEDIA_OUTBOX_RETRY adminUserId={} outboxId={} mediaId={} previousStatus={} newStatus={} timestamp={} outcome=ERROR_ROLLED_BACK",
                        adminUserId,
                        outboxId,
                        mediaId,
                        previousStatus,
                        previousStatus,
                        timestamp
                    );
                }
            }
        });
    }

    private void registerSuccessAuditAfterCommit(
        Long adminUserId,
        Long outboxId,
        Long mediaId,
        MediaDeleteOutboxStatus previousStatus,
        MediaDeleteOutboxStatus newStatus,
        LocalDateTime timestamp,
        String outcome,
        String note
    ) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    log.info(
                        "ADMIN_MEDIA_OUTBOX_RETRY adminUserId={} outboxId={} mediaId={} previousStatus={} newStatus={} timestamp={} outcome={} note={}",
                        adminUserId,
                        outboxId,
                        mediaId,
                        previousStatus,
                        newStatus,
                        timestamp,
                        outcome,
                        note
                    );
                }
            });
        } else {
            log.info(
                "ADMIN_MEDIA_OUTBOX_RETRY adminUserId={} outboxId={} mediaId={} previousStatus={} newStatus={} timestamp={} outcome={} note={}",
                adminUserId,
                outboxId,
                mediaId,
                previousStatus,
                newStatus,
                timestamp,
                outcome,
                note
            );
        }
    }

    private void logRejected(
        Long adminUserId,
        Long outboxId,
        Long mediaId,
        MediaDeleteOutboxStatus previousStatus,
        LocalDateTime timestamp,
        String reason
    ) {
        log.warn(
            "ADMIN_MEDIA_OUTBOX_RETRY adminUserId={} outboxId={} mediaId={} previousStatus={} newStatus={} timestamp={} outcome=REJECTED reason={}",
            adminUserId,
            outboxId,
            mediaId,
            previousStatus,
            previousStatus,
            timestamp,
            reason
        );
    }

    private AdminMediaItemResponse toItemResponse(MediaFile media) {
        User owner = media.getOwner();
        return new AdminMediaItemResponse(
            media.getId(),
            owner != null ? owner.getId() : null,
            owner != null ? owner.getEmail() : null,
            media.getVisibility(),
            media.getPurpose(),
            media.getMediaType(),
            media.getOriginalFilename(),
            media.getMimeType(),
            media.getSizeBytes(),
            media.getSnapshotProtected(),
            media.getStatus(),
            media.getExpiresAt(),
            media.getDeletedAt(),
            media.getCreatedAt(),
            media.getUpdatedAt()
        );
    }

    private AdminMediaLinkSummary toLinkSummary(MediaLink link) {
        return new AdminMediaLinkSummary(
            link.getId(),
            link.getEntityType(),
            link.getEntityId(),
            link.getDisplayOrder(),
            link.getCreatedAt()
        );
    }

    private AdminMediaOutboxSummary toOutboxSummary(MediaDeleteOutbox outbox) {
        return new AdminMediaOutboxSummary(
            outbox.getId(),
            outbox.getStatus(),
            outbox.getRetryCount(),
            outbox.getNextRetryAt(),
            outbox.getLockedUntil(),
            outbox.getLockedBy(),
            outbox.getLastError(),
            outbox.getCreatedAt(),
            outbox.getUpdatedAt()
        );
    }

    private AdminMediaOutboxItemResponse toOutboxItemResponse(MediaDeleteOutbox outbox) {
        MediaFile media = outbox.getMedia();
        return new AdminMediaOutboxItemResponse(
            outbox.getId(),
            media != null ? media.getId() : null,
            media != null ? media.getOriginalFilename() : null,
            media != null ? media.getPurpose() : null,
            outbox.getVisibility(),
            outbox.getStorageKey(),
            outbox.getStatus(),
            outbox.getRetryCount(),
            outbox.getNextRetryAt(),
            outbox.getLockedUntil(),
            outbox.getLockedBy(),
            outbox.getLastError(),
            outbox.getCreatedAt(),
            outbox.getUpdatedAt()
        );
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static Long parsePositiveLongOrNull(String value) {
        if (value == null) {
            return null;
        }
        try {
            long parsed = Long.parseLong(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
