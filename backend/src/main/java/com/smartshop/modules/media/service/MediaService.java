package com.smartshop.modules.media.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.config.MediaUploadProperties;
import com.smartshop.modules.media.dto.MediaUploadResponse;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.service.MediaValidationService.ValidatedMediaUpload;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.media.storage.StoragePutRequest;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int UPLOAD_LEASE_GUARD_MINUTES = 5;
    private static final List<MediaStatus> TEMP_QUOTA_STATUSES = List.of(
        MediaStatus.UPLOADING,
        MediaStatus.PENDING_ATTACH
    );

    private final MediaValidationService validationService;
    private final MediaUploadProperties uploadProperties;
    private final StorageProvider storageProvider;
    private final MediaFileRepository mediaFileRepository;
    private final MediaDeleteOutboxRepository outboxRepository;
    private final UserRepository userRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Autowired
    public MediaService(
        MediaValidationService validationService,
        MediaUploadProperties uploadProperties,
        StorageProvider storageProvider,
        MediaFileRepository mediaFileRepository,
        MediaDeleteOutboxRepository outboxRepository,
        UserRepository userRepository,
        TransactionTemplate transactionTemplate
    ) {
        this(
            validationService,
            uploadProperties,
            storageProvider,
            mediaFileRepository,
            outboxRepository,
            userRepository,
            transactionTemplate,
            Clock.system(APP_ZONE)
        );
    }

    public MediaService(
        MediaValidationService validationService,
        MediaUploadProperties uploadProperties,
        StorageProvider storageProvider,
        MediaFileRepository mediaFileRepository,
        MediaDeleteOutboxRepository outboxRepository,
        UserRepository userRepository,
        TransactionTemplate transactionTemplate,
        Clock clock
    ) {
        this.validationService = validationService;
        this.uploadProperties = uploadProperties;
        this.storageProvider = storageProvider;
        this.mediaFileRepository = mediaFileRepository;
        this.outboxRepository = outboxRepository;
        this.userRepository = userRepository;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    public MediaUploadResponse uploadMedia(Long ownerUserId, MultipartFile file, MediaPurpose purpose) {
        if (ownerUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }

        ValidatedMediaUpload validated = validationService.validateForUpload(file, purpose);
        String uploadToken = UUID.randomUUID().toString();

        Phase1Record phase1 = executePhase1(ownerUserId, validated, uploadToken);

        LocalDateTime beforeUpload = LocalDateTime.now(clock);
        if (!beforeUpload.isBefore(phase1.expiresAt().minusMinutes(UPLOAD_LEASE_GUARD_MINUTES))) {
            markUploadAbortedWithoutOutbox(phase1.mediaId(), uploadToken);
            throw new BusinessException(
                HttpStatus.REQUEST_TIMEOUT,
                "MEDIA_UPLOAD_LEASE_EXPIRED",
                "Upload lease expired before storage transfer"
            );
        }

        UploadTransferResult transferResult = transferToStorage(file, validated, phase1.mediaId(), uploadToken);

        LocalDateTime pendingAttachExpiresAt = executePhase2OrCleanup(
            phase1.mediaId(),
            uploadToken,
            validated,
            transferResult
        );

        String publicUrl = validated.visibility() == MediaVisibility.PUBLIC
            ? storageProvider.buildPublicUrl(validated.storageKey())
            : null;

        return MediaUploadResponse.builder()
            .mediaId(phase1.mediaId())
            .visibility(validated.visibility())
            .purpose(validated.purpose())
            .mediaType(validated.mediaType())
            .mimeType(validated.mimeType())
            .originalFilename(validated.sanitizedFilename())
            .sizeBytes(transferResult.actualSizeBytes())
            .checksumSha256(transferResult.checksumSha256())
            .status(MediaStatus.PENDING_ATTACH)
            .publicUrl(publicUrl)
            .expiresAt(pendingAttachExpiresAt)
            .build();
    }

    private Phase1Record executePhase1(Long ownerUserId, ValidatedMediaUpload validated, String uploadToken) {
        Phase1Record result = transactionTemplate.execute(status -> {
            User owner = userRepository.lockByIdForUpdate(ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

            long tempCount = mediaFileRepository.countByOwnerIdAndStatusIn(ownerUserId, TEMP_QUOTA_STATUSES);
            if (tempCount >= uploadProperties.getUserTempMaxFiles()) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_QUOTA_EXCEEDED",
                    "Temporary media file count limit exceeded (max " + uploadProperties.getUserTempMaxFiles() + ")"
                );
            }

            long tempBytes = mediaFileRepository.sumSizeBytesByOwnerIdAndStatusIn(ownerUserId, TEMP_QUOTA_STATUSES);
            if (tempBytes + validated.expectedSizeBytes() > uploadProperties.getUserTempMaxBytes()) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_QUOTA_EXCEEDED",
                    "Temporary media storage quota exceeded (max 150 MB)"
                );
            }

            LocalDateTime now = LocalDateTime.now(clock);
            LocalDateTime uploadingExpiresAt = now.plusMinutes(uploadProperties.getUploadingTtlMinutes());

            MediaFile mediaFile = mediaFileRepository.save(MediaFile.builder()
                .owner(owner)
                .storageProvider(StorageProviderType.CLOUDFLARE_R2)
                .visibility(validated.visibility())
                .purpose(validated.purpose())
                .mediaType(validated.mediaType())
                .storageKey(validated.storageKey())
                .originalFilename(validated.sanitizedFilename())
                .mimeType(validated.mimeType())
                .sizeBytes(validated.expectedSizeBytes())
                .snapshotProtected(Boolean.FALSE)
                .status(MediaStatus.UPLOADING)
                .uploadToken(uploadToken)
                .expiresAt(uploadingExpiresAt)
                .build());

            return new Phase1Record(mediaFile.getId(), uploadingExpiresAt);
        });
        if (result == null) {
            throw new IllegalStateException("Phase 1 upload transaction returned null");
        }
        return result;
    }

    private UploadTransferResult transferToStorage(
        MultipartFile file,
        ValidatedMediaUpload validated,
        Long mediaId,
        String uploadToken
    ) {
        try (CountingDigestInputStream stream = new CountingDigestInputStream(file.getInputStream())) {
            storageProvider.putObject(StoragePutRequest.builder()
                .visibility(validated.visibility())
                .storageKey(validated.storageKey())
                .inputStream(stream)
                .contentLength(validated.expectedSizeBytes())
                .contentType(validated.mimeType())
                .metadata(Map.of(
                    "purpose", validated.purpose().name(),
                    "media-id", String.valueOf(mediaId)
                ))
                .build());

            long actualBytes = stream.getBytesRead();
            if (actualBytes != validated.expectedSizeBytes() || actualBytes <= 0) {
                cleanupAfterFailedTransfer(mediaId, uploadToken, validated.visibility(), validated.storageKey(), true);
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_SIZE_MISMATCH",
                    "Actual file size does not match declared upload size"
                );
            }
            return new UploadTransferResult(actualBytes, stream.getSha256Hex());
        } catch (IOException ex) {
            cleanupAfterFailedTransfer(mediaId, uploadToken, validated.visibility(), validated.storageKey(), false);
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_UNREADABLE_FILE", "Failed to read uploaded file");
        } catch (RuntimeException ex) {
            cleanupAfterFailedTransfer(mediaId, uploadToken, validated.visibility(), validated.storageKey(), false);
            throw ex;
        }
    }

    private LocalDateTime executePhase2OrCleanup(
        Long mediaId,
        String uploadToken,
        ValidatedMediaUpload validated,
        UploadTransferResult transferResult
    ) {
        try {
            LocalDateTime expiresAt = transactionTemplate.execute(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                LocalDateTime pendingAttachExpiresAt = now.plusHours(uploadProperties.getPendingAttachTtlHours());
                int updated = mediaFileRepository.markPendingAttachIfUploading(
                    mediaId,
                    uploadToken,
                    transferResult.checksumSha256(),
                    transferResult.actualSizeBytes(),
                    validated.mimeType(),
                    pendingAttachExpiresAt,
                    now
                );
                if (updated == 0) {
                    throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "MEDIA_UPLOAD_STATE_CONFLICT",
                        "Media upload record is no longer in valid UPLOADING state"
                    );
                }
                return pendingAttachExpiresAt;
            });
            if (expiresAt == null) {
                throw new IllegalStateException("Phase 2 upload transaction returned null");
            }
            return expiresAt;
        } catch (RuntimeException phase2Ex) {
            bestEffortDeleteAndEnqueueIfNeeded(mediaId, uploadToken, validated.visibility(), validated.storageKey(), phase2Ex);
            throw phase2Ex;
        }
    }

    private void markUploadAbortedWithoutOutbox(Long mediaId, String uploadToken) {
        try {
            transactionTemplate.executeWithoutResult(status ->
                mediaFileRepository.markDeletedIfUploading(mediaId, uploadToken, LocalDateTime.now(clock))
            );
        } catch (RuntimeException ex) {
            log.warn("Failed to mark aborted upload as DELETED for mediaId={}", mediaId, ex);
        }
    }

    private void cleanupAfterFailedTransfer(
        Long mediaId,
        String uploadToken,
        MediaVisibility visibility,
        String storageKey,
        boolean unusedDeleteFlag
    ) {
        cleanupFailedUploadSafely(
            mediaId,
            uploadToken,
            visibility,
            storageKey,
            "Best-effort delete failed after R2 transfer failure",
            null
        );
    }

    private void bestEffortDeleteAndEnqueueIfNeeded(
        Long mediaId,
        String uploadToken,
        MediaVisibility visibility,
        String storageKey,
        RuntimeException phase2Ex
    ) {
        cleanupFailedUploadSafely(
            mediaId,
            uploadToken,
            visibility,
            storageKey,
            "Best-effort delete failed after Phase 2 DB failure",
            phase2Ex
        );
    }

    private void cleanupFailedUploadSafely(
        Long mediaId,
        String uploadToken,
        MediaVisibility visibility,
        String storageKey,
        String outboxError,
        RuntimeException parentEx
    ) {
        CleanupIntent intent = claimCleanupIntentFailClosed(
            mediaId,
            uploadToken,
            visibility,
            storageKey,
            outboxError,
            parentEx
        );
        if (!intent.eligible() || intent.outboxId() == null) {
            return;
        }

        boolean deletedFromStorage = false;
        String deleteFailureReason = null;
        try {
            storageProvider.deleteObject(visibility, storageKey);
            deletedFromStorage = true;
        } catch (RuntimeException deleteEx) {
            deleteFailureReason = truncateError(deleteEx.getMessage(), outboxError);
            log.error(
                "Best-effort R2 delete failed for mediaId={}, outboxId={}, key={}",
                mediaId,
                intent.outboxId(),
                storageKey,
                deleteEx
            );
            if (parentEx != null) {
                parentEx.addSuppressed(deleteEx);
            }
        }

        if (deletedFromStorage) {
            finalizeDeletedAfterStorageCleanup(mediaId, intent.outboxId(), visibility, storageKey, parentEx);
        } else {
            recordOutboxAttemptFailure(intent.outboxId(), deleteFailureReason, parentEx);
        }
    }

    private CleanupIntent claimCleanupIntentFailClosed(
        Long mediaId,
        String uploadToken,
        MediaVisibility visibility,
        String storageKey,
        String initialReason,
        RuntimeException parentEx
    ) {
        try {
            CleanupIntent result = transactionTemplate.execute(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                int claimed = mediaFileRepository.markPendingDeleteIfUploading(mediaId, uploadToken, now);
                if (claimed > 0) {
                    Long outboxId = persistOutboxIfAbsent(mediaId, visibility, storageKey, initialReason, now);
                    return new CleanupIntent(outboxId != null, outboxId);
                }

                MediaFile current = mediaFileRepository.findById(mediaId).orElse(null);
                if (current == null) {
                    log.warn("Fail-closed cleanup skipped: mediaId={} not found", mediaId);
                    return CleanupIntent.ineligible();
                }
                if (current.getStatus() == MediaStatus.ATTACHED || current.getStatus() == MediaStatus.RETAINED) {
                    log.info(
                        "Cleanup skipped for protected mediaId={} with status={}",
                        mediaId,
                        current.getStatus()
                    );
                    return CleanupIntent.ineligible();
                }
                if (current.getStatus() == MediaStatus.PENDING_DELETE) {
                    if (!outboxRepository.existsByMediaId(mediaId)) {
                        Long repairedOutboxId = persistOutboxIfAbsent(
                            mediaId,
                            visibility,
                            storageKey,
                            "Repaired missing outbox for PENDING_DELETE media",
                            now
                        );
                        return new CleanupIntent(repairedOutboxId != null, repairedOutboxId);
                    }
                    log.info("Cleanup skipped for mediaId={}: outbox entry already exists", mediaId);
                    return CleanupIntent.ineligible();
                }

                log.info(
                    "Fail-closed cleanup skipped for mediaId={} with status={}",
                    mediaId,
                    current.getStatus()
                );
                return CleanupIntent.ineligible();
            });
            return result != null ? result : CleanupIntent.ineligible();
        } catch (RuntimeException dbEx) {
            log.error(
                "Fail-closed: could not claim cleanup or persist outbox for mediaId={}; skipping R2 delete for worker recovery",
                mediaId,
                dbEx
            );
            if (parentEx != null) {
                parentEx.addSuppressed(dbEx);
            }
            return CleanupIntent.ineligible();
        }
    }

    private Long persistOutboxIfAbsent(
        Long mediaId,
        MediaVisibility visibility,
        String storageKey,
        String lastError,
        LocalDateTime now
    ) {
        if (outboxRepository.existsByMediaId(mediaId)) {
            return outboxRepository.findByMediaId(mediaId).map(MediaDeleteOutbox::getId).orElse(null);
        }
        MediaFile ref = mediaFileRepository.getReferenceById(mediaId);
        MediaDeleteOutbox saved = outboxRepository.save(MediaDeleteOutbox.builder()
            .media(ref)
            .visibility(visibility)
            .storageKey(storageKey)
            .status(MediaDeleteOutboxStatus.PENDING)
            .retryCount(0)
            .nextRetryAt(now)
            .lastError(truncateError(lastError, null))
            .build());
        return saved.getId();
    }

    private void finalizeDeletedAfterStorageCleanup(
        Long mediaId,
        Long outboxId,
        MediaVisibility visibility,
        String storageKey,
        RuntimeException parentEx
    ) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                int updated = mediaFileRepository.markDeletedIfPendingDelete(mediaId, now);
                if (updated == 0) {
                    log.warn(
                        "Skipped marking mediaId={} as DELETED because status is no longer PENDING_DELETE",
                        mediaId
                    );
                }
                outboxRepository.markDoneIfPending(outboxId, now);
            });
        } catch (RuntimeException cleanupEx) {
            log.error(
                "Recovery preserved via outboxId={}: R2 delete succeeded for mediaId={}, visibility={}, key={}, but DB finalization failed.",
                outboxId,
                mediaId,
                visibility,
                storageKey,
                cleanupEx
            );
            if (parentEx != null) {
                parentEx.addSuppressed(cleanupEx);
            }
        }
    }

    private void recordOutboxAttemptFailure(
        Long outboxId,
        String lastError,
        RuntimeException parentEx
    ) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(clock);
                outboxRepository.recordFailureIfPending(
                    outboxId,
                    now.plusSeconds(30),
                    truncateError(lastError, "R2 delete failed"),
                    now
                );
            });
        } catch (RuntimeException dbEx) {
            log.warn(
                "Failed to update retry metadata for outboxId={}; persisted PENDING outbox remains recoverable",
                outboxId,
                dbEx
            );
            if (parentEx != null) {
                parentEx.addSuppressed(dbEx);
            }
        }
    }

    private static String truncateError(String message, String fallback) {
        String value = (message == null || message.isBlank()) ? fallback : message;
        if (value == null) {
            return null;
        }
        return value.length() > 500 ? value.substring(0, 500) : value;
    }

    private record CleanupIntent(boolean eligible, Long outboxId) {
        static CleanupIntent ineligible() {
            return new CleanupIntent(false, null);
        }
    }

    private record Phase1Record(Long mediaId, LocalDateTime expiresAt) {
    }

    private record UploadTransferResult(long actualSizeBytes, String checksumSha256) {
    }
}
