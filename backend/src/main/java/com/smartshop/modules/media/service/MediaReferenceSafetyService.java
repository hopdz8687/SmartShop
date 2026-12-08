package com.smartshop.modules.media.service;

import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.media.config.MediaR2Properties;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.MediaStorageException;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class MediaReferenceSafetyService {

    private final MediaLinkRepository mediaLinkRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductImageRepository productImageRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final MediaR2Properties r2Properties;
    private final StorageProvider storageProvider;

    public MediaReferenceSafetyService(
        MediaLinkRepository mediaLinkRepository,
        OrderItemRepository orderItemRepository,
        ProductImageRepository productImageRepository,
        UserRepository userRepository,
        StoreRepository storeRepository,
        ReturnRequestRepository returnRequestRepository,
        MediaR2Properties r2Properties,
        StorageProvider storageProvider
    ) {
        this.mediaLinkRepository = mediaLinkRepository;
        this.orderItemRepository = orderItemRepository;
        this.productImageRepository = productImageRepository;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.r2Properties = r2Properties;
        this.storageProvider = storageProvider;
    }

    public String extractStorageKeyIfManagedPublicUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank() || r2Properties == null) {
            return null;
        }
        String baseUrl = r2Properties.getPublicBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return null;
        }
        String normalizedBase = stripTrailingSlashes(baseUrl.trim()) + "/";
        String trimmedUrl = rawUrl.trim();
        if (!trimmedUrl.startsWith(normalizedBase)) {
            return null;
        }
        String key = normalizeKey(trimmedUrl.substring(normalizedBase.length()));
        return key.isEmpty() ? null : key;
    }

    public String resolvePublicUrlOrNull(MediaVisibility visibility, String storageKey) {
        if (visibility != MediaVisibility.PUBLIC || storageKey == null || storageKey.isBlank()) {
            return null;
        }
        String normalizedKey = normalizeKey(storageKey);
        if (normalizedKey.isEmpty()) {
            return null;
        }
        if (r2Properties != null && r2Properties.getPublicBaseUrl() != null && !r2Properties.getPublicBaseUrl().isBlank()) {
            return stripTrailingSlashes(r2Properties.getPublicBaseUrl().trim()) + "/" + normalizedKey;
        }
        if (storageProvider == null) {
            return null;
        }
        try {
            String url = storageProvider.buildPublicUrl(normalizedKey);
            return (url != null && !url.isBlank()) ? url.trim() : null;
        } catch (MediaStorageException ex) {
            return null;
        }
    }

    public PreDeleteVerificationResult verifyBeforePhysicalDelete(MediaFile media) {
        if (media == null || media.getId() == null) {
            return new PreDeleteVerificationResult(Outcome.ABORT_REFERENCED, "MediaFile record is invalid");
        }
        if (mediaLinkRepository.existsByMediaId(media.getId())) {
            return new PreDeleteVerificationResult(Outcome.REATTACHED_ACTIVE, "Media still has active media_links");
        }
        if (Boolean.TRUE.equals(media.getSnapshotProtected())) {
            return new PreDeleteVerificationResult(Outcome.RETAIN_SNAPSHOT, "Media is marked snapshot_protected");
        }

        String normalizedKey = normalizeKey(media.getStorageKey());
        if (normalizedKey.isEmpty()) {
            return new PreDeleteVerificationResult(Outcome.ABORT_REFERENCED, "Media storageKey is blank");
        }
        String publicUrl = resolvePublicUrlOrNull(media.getVisibility(), normalizedKey);

        if (orderItemRepository.existsByProductImageReference(publicUrl, normalizedKey)) {
            return new PreDeleteVerificationResult(
                Outcome.RETAIN_SNAPSHOT,
                "Referenced by order_items.product_image"
            );
        }
        if (productImageRepository.existsByImageUrlReference(publicUrl, normalizedKey)) {
            return new PreDeleteVerificationResult(
                Outcome.ABORT_REFERENCED,
                "Referenced by product_images.image_url"
            );
        }
        if (userRepository.existsByAvatarUrlReference(publicUrl, normalizedKey)) {
            return new PreDeleteVerificationResult(
                Outcome.ABORT_REFERENCED,
                "Referenced by users.avatar_url"
            );
        }
        if (storeRepository.existsByLogoOrCoverUrlReference(publicUrl, normalizedKey)) {
            return new PreDeleteVerificationResult(
                Outcome.ABORT_REFERENCED,
                "Referenced by stores.logo_url or stores.cover_url"
            );
        }
        if (returnRequestRepository.existsByEvidenceUrlsReference(publicUrl, normalizedKey)) {
            return new PreDeleteVerificationResult(
                Outcome.ABORT_REFERENCED,
                "Referenced by return_requests.evidence_urls"
            );
        }

        return new PreDeleteVerificationResult(Outcome.SAFE_TO_DELETE, "No active or legacy references found");
    }

    public Set<String> findReferencedStorageKeysInLegacyTables(MediaVisibility visibility, List<String> storageKeys) {
        Set<String> referencedKeys = new HashSet<>();
        if (storageKeys == null || storageKeys.isEmpty()) {
            return referencedKeys;
        }

        Map<String, String> publicUrlToKey = new HashMap<>();
        for (String rawKey : storageKeys) {
            if (rawKey == null || rawKey.isBlank()) {
                continue;
            }
            String normalizedKey = normalizeKey(rawKey);
            String publicUrl = resolvePublicUrlOrNull(visibility, normalizedKey);
            if (publicUrl != null) {
                publicUrlToKey.put(publicUrl, rawKey);
            } else if (visibility == MediaVisibility.PUBLIC) {
                if (orderItemRepository.existsByProductImageReference(null, normalizedKey)
                    || productImageRepository.existsByImageUrlReference(null, normalizedKey)
                    || userRepository.existsByAvatarUrlReference(null, normalizedKey)
                    || storeRepository.existsByLogoOrCoverUrlReference(null, normalizedKey)) {
                    referencedKeys.add(rawKey);
                }
            }
            if (returnRequestRepository.existsByEvidenceUrlsReference(publicUrl, normalizedKey)) {
                referencedKeys.add(rawKey);
            }
        }

        if (!publicUrlToKey.isEmpty()) {
            Set<String> candidateUrls = publicUrlToKey.keySet();
            for (String matched : orderItemRepository.findReferencedProductImages(candidateUrls)) {
                addMatchedKey(referencedKeys, publicUrlToKey, matched);
            }
            for (String matched : productImageRepository.findReferencedImageUrls(candidateUrls)) {
                addMatchedKey(referencedKeys, publicUrlToKey, matched);
            }
            for (String matched : userRepository.findReferencedAvatarUrls(candidateUrls)) {
                addMatchedKey(referencedKeys, publicUrlToKey, matched);
            }
            for (String matched : storeRepository.findReferencedLogoUrls(candidateUrls)) {
                addMatchedKey(referencedKeys, publicUrlToKey, matched);
            }
            for (String matched : storeRepository.findReferencedCoverUrls(candidateUrls)) {
                addMatchedKey(referencedKeys, publicUrlToKey, matched);
            }
        }

        return referencedKeys;
    }

    private static void addMatchedKey(
        Set<String> referencedKeys,
        Map<String, String> publicUrlToKey,
        String matchedUrl
    ) {
        if (matchedUrl == null) {
            return;
        }
        String key = publicUrlToKey.get(matchedUrl);
        if (key != null) {
            referencedKeys.add(key);
        }
    }

    private static String normalizeKey(String key) {
        if (key == null) {
            return "";
        }
        String normalized = key.trim();
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    private static String stripTrailingSlashes(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    public enum Outcome {
        SAFE_TO_DELETE,
        REATTACHED_ACTIVE,
        RETAIN_SNAPSHOT,
        ABORT_REFERENCED
    }

    public record PreDeleteVerificationResult(Outcome outcome, String reason) {
    }
}
