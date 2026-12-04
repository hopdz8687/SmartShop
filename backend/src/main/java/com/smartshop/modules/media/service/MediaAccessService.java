package com.smartshop.modules.media.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.repository.ConversationParticipantRepository;
import com.smartshop.modules.chat.repository.MessageRepository;
import com.smartshop.modules.chat.repository.MessageUserDeletionRepository;
import com.smartshop.modules.media.config.MediaR2Properties;
import com.smartshop.modules.media.dto.MediaAccessUrlResponse;
import com.smartshop.modules.media.dto.ReturnEvidenceMediaResponse;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
public class MediaAccessService {

    public static final int MAX_SIGNED_URL_TTL_SECONDS = 600;
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MediaFileRepository mediaFileRepository;
    private final MediaLinkRepository mediaLinkRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final MessageRepository messageRepository;
    private final ConversationParticipantRepository conversationParticipantRepository;
    private final MessageUserDeletionRepository messageUserDeletionRepository;
    private final StorageProvider storageProvider;
    private final MediaR2Properties r2Properties;
    private final TransactionTemplate readOnlyTxTemplate;
    private final Clock clock;

    @Autowired
    public MediaAccessService(
        MediaFileRepository mediaFileRepository,
        MediaLinkRepository mediaLinkRepository,
        ReturnRequestRepository returnRequestRepository,
        MessageRepository messageRepository,
        ConversationParticipantRepository conversationParticipantRepository,
        MessageUserDeletionRepository messageUserDeletionRepository,
        StorageProvider storageProvider,
        MediaR2Properties r2Properties,
        PlatformTransactionManager transactionManager
    ) {
        this(
            mediaFileRepository,
            mediaLinkRepository,
            returnRequestRepository,
            messageRepository,
            conversationParticipantRepository,
            messageUserDeletionRepository,
            storageProvider,
            r2Properties,
            createReadOnlyTemplate(transactionManager),
            Clock.system(APP_ZONE)
        );
    }

    public MediaAccessService(
        MediaFileRepository mediaFileRepository,
        MediaLinkRepository mediaLinkRepository,
        ReturnRequestRepository returnRequestRepository,
        MessageRepository messageRepository,
        ConversationParticipantRepository conversationParticipantRepository,
        MessageUserDeletionRepository messageUserDeletionRepository,
        StorageProvider storageProvider,
        MediaR2Properties r2Properties,
        TransactionTemplate readOnlyTxTemplate,
        Clock clock
    ) {
        this.mediaFileRepository = mediaFileRepository;
        this.mediaLinkRepository = mediaLinkRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.messageRepository = messageRepository;
        this.conversationParticipantRepository = conversationParticipantRepository;
        this.messageUserDeletionRepository = messageUserDeletionRepository;
        this.storageProvider = storageProvider;
        this.r2Properties = r2Properties;
        this.readOnlyTxTemplate = readOnlyTxTemplate;
        this.clock = clock;
    }

    public MediaAccessUrlResponse generateAccessUrl(
        Long mediaId,
        Long actorUserId,
        boolean isAdmin,
        Integer requestedTtlSeconds
    ) {
        return generateReturnEvidenceAccessUrl(mediaId, actorUserId, isAdmin, requestedTtlSeconds);
    }

    public MediaAccessUrlResponse generateReturnEvidenceAccessUrl(
        Long mediaId,
        Long actorUserId,
        boolean isAdmin,
        Integer requestedTtlSeconds
    ) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        if (mediaId == null || mediaId <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_INVALID_ID", "Media ID must be positive");
        }

        int effectiveTtlSeconds = resolveAndValidateTtl(requestedTtlSeconds);
        VerifiedPrivateMedia verified = verifyAccessInReadOnlyTx(mediaId, actorUserId, isAdmin);

        String signedUrl = storageProvider.generatePresignedGetUrl(
            verified.visibility(),
            verified.storageKey(),
            Duration.ofSeconds(effectiveTtlSeconds)
        );
        LocalDateTime expiresAt = LocalDateTime.now(clock).plusSeconds(effectiveTtlSeconds);
        return new MediaAccessUrlResponse(signedUrl, expiresAt);
    }

    public List<ReturnEvidenceMediaResponse> listReturnEvidenceMedia(
        Long returnRequestId,
        Long actorUserId,
        ReturnAccessScope scope
    ) {
        if (scope != ReturnAccessScope.ADMIN && actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        if (returnRequestId == null || returnRequestId <= 0) {
            throw new ResourceNotFoundException("RETURN_NOT_FOUND", "Return request not found");
        }

        List<ReturnEvidenceMediaResponse> result = readOnlyTxTemplate.execute(status -> {
            ReturnRequest returnRequest = returnRequestRepository.findAccessScopeById(returnRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("RETURN_NOT_FOUND", "Return request not found"));

            Long customerId = returnRequest.getCustomer().getId();
            Long sellerUserId = (returnRequest.getStore() != null && returnRequest.getStore().getUser() != null)
                ? returnRequest.getStore().getUser().getId()
                : null;

            boolean authorized = switch (scope) {
                case CUSTOMER -> customerId.equals(actorUserId);
                case SELLER -> sellerUserId != null && sellerUserId.equals(actorUserId);
                case ADMIN -> true;
            };
            if (!authorized) {
                throw new ResourceNotFoundException("RETURN_NOT_FOUND", "Return request not found");
            }

            return mediaLinkRepository.findValidReturnEvidenceLinks(
                    MediaEntityType.RETURN_REQUEST,
                    returnRequestId,
                    MediaVisibility.PRIVATE,
                    MediaPurpose.RETURN_EVIDENCE,
                    MediaStatus.ATTACHED,
                    customerId
                )
                .stream()
                .map(link -> {
                    MediaFile media = link.getMedia();
                    return new ReturnEvidenceMediaResponse(
                        media.getId(),
                        media.getMediaType(),
                        media.getOriginalFilename(),
                        media.getMimeType(),
                        media.getSizeBytes(),
                        link.getDisplayOrder(),
                        media.getCreatedAt()
                    );
                })
                .toList();
        });

        return result != null ? result : List.of();
    }

    public enum ReturnAccessScope {
        CUSTOMER,
        SELLER,
        ADMIN
    }

    private int resolveAndValidateTtl(Integer requestedTtlSeconds) {
        int configuredTtl = r2Properties.getSignedUrlTtlSeconds();
        if (configuredTtl <= 0 || configuredTtl > MAX_SIGNED_URL_TTL_SECONDS) {
            throw new BusinessException(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "MEDIA_INVALID_TTL_CONFIG",
                "Configured signed URL TTL must be between 1 and " + MAX_SIGNED_URL_TTL_SECONDS + " seconds"
            );
        }

        int ttl = requestedTtlSeconds != null ? requestedTtlSeconds : configuredTtl;
        if (ttl <= 0 || ttl > MAX_SIGNED_URL_TTL_SECONDS) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_INVALID_TTL",
                "Signed URL TTL must be between 1 and " + MAX_SIGNED_URL_TTL_SECONDS + " seconds"
            );
        }
        return ttl;
    }

    private VerifiedPrivateMedia verifyAccessInReadOnlyTx(Long mediaId, Long actorUserId, boolean isAdmin) {
        VerifiedPrivateMedia result = readOnlyTxTemplate.execute(status -> {
            MediaFile media = mediaFileRepository.findById(mediaId)
                .orElseThrow(() -> new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found"));

            if (media.getVisibility() != MediaVisibility.PRIVATE) {
                if (!isAdmin && !media.getOwner().getId().equals(actorUserId)) {
                    throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
                }
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_ACCESS_URL_NOT_SUPPORTED",
                    "Signed access URL is only supported for private media"
                );
            }

            if (media.getPurpose() == MediaPurpose.CHAT_MEDIA) {
                return verifyChatMediaAccess(media, actorUserId);
            }

            if (media.getPurpose() != MediaPurpose.RETURN_EVIDENCE) {
                if (!isAdmin && !media.getOwner().getId().equals(actorUserId)) {
                    throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
                }
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_ACCESS_URL_NOT_SUPPORTED",
                    "Signed access URL is only supported for private return evidence or chat media"
                );
            }

            if (media.getStatus() != MediaStatus.ATTACHED) {
                if (!isAdmin && !media.getOwner().getId().equals(actorUserId)) {
                    throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
                }
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_INVALID_STATUS",
                    "Media is not in ATTACHED status"
                );
            }

            List<MediaLink> links = mediaLinkRepository.findByMediaIdAndEntityType(
                mediaId,
                MediaEntityType.RETURN_REQUEST
            );
            if (links.isEmpty()) {
                if (!isAdmin && !media.getOwner().getId().equals(actorUserId)) {
                    throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
                }
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_NOT_LINKED_TO_RETURN",
                    "Media is not linked to any return request"
                );
            }
            if (links.size() > 1) {
                if (!isAdmin && !media.getOwner().getId().equals(actorUserId)) {
                    throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
                }
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "MEDIA_AMBIGUOUS_LINK",
                    "Media has multiple return request links"
                );
            }

            Long returnRequestId = links.getFirst().getEntityId();
            ReturnRequest returnRequest = returnRequestRepository.findAccessScopeById(returnRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found"));

            Long customerId = returnRequest.getCustomer().getId();
            if (!media.getOwner().getId().equals(customerId)) {
                throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
            }

            boolean isCustomerOwner = customerId.equals(actorUserId);
            boolean isSellerOwner = returnRequest.getStore() != null
                && returnRequest.getStore().getUser() != null
                && returnRequest.getStore().getUser().getId().equals(actorUserId);

            if (!isAdmin && !isCustomerOwner && !isSellerOwner) {
                throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
            }

            return new VerifiedPrivateMedia(media.getVisibility(), media.getStorageKey());
        });

        if (result == null) {
            throw new IllegalStateException("Media access verification returned null");
        }
        return result;
    }

    private VerifiedPrivateMedia verifyChatMediaAccess(MediaFile media, Long actorUserId) {
        List<MediaLink> links = mediaLinkRepository.findByMediaIdAndEntityType(
            media.getId(),
            MediaEntityType.MESSAGE
        );
        if (links.size() != 1) {
            throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
        }

        Long messageId = links.getFirst().getEntityId();
        Message message = messageRepository.findById(messageId)
            .orElseThrow(() -> new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found"));

        if (message.getRecalledAt() != null) {
            throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
        }

        Long conversationId = message.getConversation().getId();
        if (!conversationParticipantRepository.existsActiveVisibleMember(conversationId, actorUserId)) {
            throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
        }

        if (messageUserDeletionRepository.existsByMessageIdAndUserId(messageId, actorUserId)) {
            throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found");
        }

        if (media.getStatus() != MediaStatus.ATTACHED) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_INVALID_STATUS",
                "Media is not in ATTACHED status"
            );
        }

        return new VerifiedPrivateMedia(media.getVisibility(), media.getStorageKey());
    }

    private static TransactionTemplate createReadOnlyTemplate(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        return template;
    }

    private record VerifiedPrivateMedia(MediaVisibility visibility, String storageKey) {
    }
}
