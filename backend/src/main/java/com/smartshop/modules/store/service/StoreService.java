package com.smartshop.modules.store.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.DuplicateResourceException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.service.MediaReferenceSafetyService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.store.dto.PublicStoreResponse;
import com.smartshop.modules.store.dto.StoreResponse;
import com.smartshop.modules.store.dto.UpdateStoreRequest;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
public class StoreService {

    private static final int MAX_SLUG_BASE_LENGTH = 200;
    private static final int MAX_SLUG_RETRIES = 5;

    private final StoreRepository storeRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final MediaFileRepository mediaFileRepository;
    private final MediaReferenceSafetyService mediaReferenceSafetyService;
    private final StorageProvider storageProvider;

    public StoreService(
        StoreRepository storeRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        MediaFileRepository mediaFileRepository,
        MediaReferenceSafetyService mediaReferenceSafetyService,
        StorageProvider storageProvider
    ) {
        this.storeRepository = storeRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.mediaFileRepository = mediaFileRepository;
        this.mediaReferenceSafetyService = mediaReferenceSafetyService;
        this.storageProvider = storageProvider;
    }

    /**
     * Creates a single Store for an approved Seller inside an existing transaction.
     * Enforces one-store-per-seller and handles concurrent slug collisions safely.
     */
    @Transactional
    public Store createStoreForApprovedSeller(User owner, String businessName) {
        if (storeRepository.existsByUserId(owner.getId())) {
            throw new DuplicateResourceException("STORE_ALREADY_EXISTS", "User already owns a store");
        }

        String baseSlug = toSlugBase(businessName);
        String candidateSlug = findAvailableSlug(baseSlug);

        for (int attempt = 0; attempt < MAX_SLUG_RETRIES; attempt++) {
            Store store = Store.builder()
                .user(owner)
                .storeName(businessName.trim())
                .slug(candidateSlug)
                .contactEmail(owner.getEmail())
                .contactPhone(owner.getPhone())
                .status(StoreStatus.ACTIVE)
                .build();
            try {
                return storeRepository.saveAndFlush(store);
            } catch (DataIntegrityViolationException ex) {
                if (storeRepository.existsByUserId(owner.getId())) {
                    throw new DuplicateResourceException("STORE_ALREADY_EXISTS", "User already owns a store");
                }
                candidateSlug = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 8);
            }
        }

        throw new DuplicateResourceException("STORE_SLUG_CONFLICT", "Unable to allocate a unique store slug");
    }

    @Transactional(readOnly = true)
    public StoreResponse getMyStore(Long sellerUserId) {
        Store store = storeRepository.findByUserId(sellerUserId)
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));
        return StoreResponse.from(store);
    }

    @Transactional
    public StoreResponse updateMyStore(Long sellerUserId, UpdateStoreRequest request) {
        Store existingStore = storeRepository.findByUserId(sellerUserId)
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));

        Store store = storeRepository.lockByIdForUpdate(existingStore.getId())
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));

        String oldLogoUrl = trimToNull(store.getLogoUrl());
        String newLogoUrl = trimToNull(request.getLogoUrl());

        if (!Objects.equals(oldLogoUrl, newLogoUrl)) {
            synchronizeLegacyStoreLogo(sellerUserId, store, newLogoUrl);
        }

        store.setStoreName(request.getStoreName().trim());
        store.setDescription(trimToNull(request.getDescription()));
        store.setLogoUrl(newLogoUrl);
        store.setContactEmail(trimToNull(request.getContactEmail()));
        store.setContactPhone(trimToNull(request.getContactPhone()));

        Store saved = storeRepository.saveAndFlush(store);
        return StoreResponse.from(saved);
    }

    private void synchronizeLegacyStoreLogo(Long sellerUserId, Store store, String newLogoUrl) {
        List<MediaLink> existingLogoLinks = mediaLinkRepository
            .findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(MediaEntityType.STORE, store.getId())
            .stream()
            .filter(link -> link.getMedia() != null && link.getMedia().getPurpose() == MediaPurpose.STORE_LOGO)
            .toList();

        String managedStorageKey = mediaReferenceSafetyService.extractStorageKeyIfManagedPublicUrl(newLogoUrl);
        if (managedStorageKey != null) {
            MediaFile targetMedia = mediaFileRepository.findByStorageKey(managedStorageKey)
                .orElseThrow(() -> new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found"));
            if (!targetMedia.getOwner().getId().equals(sellerUserId)) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not own this media file");
            }
            if (targetMedia.getPurpose() != MediaPurpose.STORE_LOGO) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_PURPOSE_ENTITY_MISMATCH",
                    "Media purpose must be " + MediaPurpose.STORE_LOGO
                );
            }

            boolean alreadyLinked = existingLogoLinks.stream()
                .anyMatch(link -> link.getMedia().getId().equals(targetMedia.getId()));
            if (alreadyLinked) {
                List<Long> staleLogoMediaIds = existingLogoLinks.stream()
                    .map(link -> link.getMedia().getId())
                    .filter(id -> !id.equals(targetMedia.getId()))
                    .toList();
                if (!staleLogoMediaIds.isEmpty()) {
                    mediaLinkService.detachMedia(sellerUserId, MediaEntityType.STORE, store.getId(), staleLogoMediaIds);
                }
                return;
            }

            if (mediaLinkRepository.existsByMediaId(targetMedia.getId())) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "MEDIA_ALREADY_ATTACHED",
                    "Media is already attached to another entity: " + targetMedia.getId()
                );
            }

            if (!existingLogoLinks.isEmpty()) {
                List<Long> oldMediaIds = existingLogoLinks.stream()
                    .map(link -> link.getMedia().getId())
                    .toList();
                mediaLinkService.detachMedia(sellerUserId, MediaEntityType.STORE, store.getId(), oldMediaIds);
            }

            mediaLinkService.attachMedia(
                sellerUserId,
                MediaEntityType.STORE,
                store.getId(),
                List.of(new MediaAttachItem(targetMedia.getId(), 0))
            );
            return;
        }

        if (!existingLogoLinks.isEmpty()) {
            List<Long> oldMediaIds = existingLogoLinks.stream()
                .map(link -> link.getMedia().getId())
                .toList();
            mediaLinkService.detachMedia(sellerUserId, MediaEntityType.STORE, store.getId(), oldMediaIds);
        }
    }

    @Transactional
    public StoreResponse updateMyStoreLogo(Long sellerUserId, Long mediaId) {
        return updateMyStoreMedia(sellerUserId, mediaId, MediaPurpose.STORE_LOGO);
    }

    @Transactional
    public StoreResponse updateMyStoreCover(Long sellerUserId, Long mediaId) {
        return updateMyStoreMedia(sellerUserId, mediaId, MediaPurpose.STORE_COVER);
    }

    private StoreResponse updateMyStoreMedia(Long sellerUserId, Long mediaId, MediaPurpose purpose) {
        if (mediaId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_ID_REQUIRED", "Media ID is required");
        }

        Store existingStore = storeRepository.findByUserId(sellerUserId)
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));

        Store store = storeRepository.lockByIdForUpdate(existingStore.getId())
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));

        MediaFile targetMedia = mediaFileRepository.findById(mediaId)
            .orElseThrow(() -> new ResourceNotFoundException("MEDIA_NOT_FOUND", "Media not found"));
        if (!targetMedia.getOwner().getId().equals(sellerUserId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not own this media file");
        }
        if (targetMedia.getPurpose() != purpose) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_PURPOSE_ENTITY_MISMATCH",
                "Media purpose must be " + purpose
            );
        }

        List<MediaLink> existingLinks = mediaLinkRepository
            .findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(MediaEntityType.STORE, store.getId())
            .stream()
            .filter(link -> link.getMedia() != null && link.getMedia().getPurpose() == purpose)
            .toList();

        MediaLink alreadyLinked = existingLinks.stream()
            .filter(link -> link.getMedia().getId().equals(mediaId))
            .findFirst()
            .orElse(null);

        if (alreadyLinked != null) {
            String currentPublicUrl = storageProvider.buildPublicUrl(alreadyLinked.getMedia().getStorageKey());
            String currentFieldUrl = purpose == MediaPurpose.STORE_COVER ? store.getCoverUrl() : store.getLogoUrl();
            if (!currentPublicUrl.equals(currentFieldUrl)) {
                if (purpose == MediaPurpose.STORE_COVER) {
                    store.setCoverUrl(currentPublicUrl);
                } else {
                    store.setLogoUrl(currentPublicUrl);
                }
                store = storeRepository.saveAndFlush(store);
            }
            return StoreResponse.from(store);
        }

        if (!existingLinks.isEmpty()) {
            List<Long> oldMediaIds = existingLinks.stream()
                .map(link -> link.getMedia().getId())
                .toList();
            mediaLinkService.detachMedia(sellerUserId, MediaEntityType.STORE, store.getId(), oldMediaIds);
        }

        List<MediaLink> attached = mediaLinkService.attachMedia(
            sellerUserId,
            MediaEntityType.STORE,
            store.getId(),
            List.of(new MediaAttachItem(mediaId, 0))
        );

        String publicUrl = storageProvider.buildPublicUrl(attached.get(0).getMedia().getStorageKey());
        if (purpose == MediaPurpose.STORE_COVER) {
            store.setCoverUrl(publicUrl);
        } else {
            store.setLogoUrl(publicUrl);
        }
        Store saved = storeRepository.saveAndFlush(store);

        return StoreResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PublicStoreResponse getPublicStore(Long storeId) {
        Store store = storeRepository.findByIdAndStatusAndDeletedAtIsNull(storeId, StoreStatus.ACTIVE)
            .filter(s -> s.getUser() != null
                && s.getUser().getDeletedAt() == null
                && s.getUser().getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found"));
        return PublicStoreResponse.from(store);
    }

    private String findAvailableSlug(String baseSlug) {
        if (!storeRepository.existsBySlug(baseSlug)) {
            return baseSlug;
        }
        int suffix = 2;
        while (suffix <= 50) {
            String candidate = baseSlug + "-" + suffix;
            if (!storeRepository.existsBySlug(candidate)) {
                return candidate;
            }
            suffix++;
        }
        return baseSlug + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private String toSlugBase(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-+|-+$", "");

        if (normalized.isEmpty()) {
            return "store";
        }
        if (normalized.length() > MAX_SLUG_BASE_LENGTH) {
            return normalized.substring(0, MAX_SLUG_BASE_LENGTH).replaceAll("-+$", "");
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
