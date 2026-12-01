package com.smartshop.modules.media.storage;

import com.smartshop.modules.media.entity.MediaVisibility;

import java.time.Duration;
import java.util.Optional;

public interface StorageProvider {

    StoragePutResult putObject(StoragePutRequest request);

    void deleteObject(MediaVisibility visibility, String storageKey);

    String generatePresignedGetUrl(MediaVisibility visibility, String storageKey, Duration ttl);

    String buildPublicUrl(String storageKey);

    Optional<StorageObjectMetadata> headObject(MediaVisibility visibility, String storageKey);

    StorageListPage listObjects(MediaVisibility visibility, String continuationToken, int maxKeys);
}
