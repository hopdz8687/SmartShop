package com.smartshop.modules.media.storage;

import com.smartshop.modules.media.entity.MediaVisibility;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.Optional;

public class UnconfiguredStorageProvider implements StorageProvider {

    private MediaStorageException notConfigured() {
        return new MediaStorageException(
            HttpStatus.SERVICE_UNAVAILABLE,
            "MEDIA_STORAGE_NOT_CONFIGURED",
            "Media storage provider is not configured (app.media.r2.enabled=false)"
        );
    }

    @Override
    public StoragePutResult putObject(StoragePutRequest request) {
        throw notConfigured();
    }

    @Override
    public void deleteObject(MediaVisibility visibility, String storageKey) {
        throw notConfigured();
    }

    @Override
    public String generatePresignedGetUrl(MediaVisibility visibility, String storageKey, Duration ttl) {
        throw notConfigured();
    }

    @Override
    public String buildPublicUrl(String storageKey) {
        throw notConfigured();
    }

    @Override
    public Optional<StorageObjectMetadata> headObject(MediaVisibility visibility, String storageKey) {
        throw notConfigured();
    }

    @Override
    public StorageListPage listObjects(MediaVisibility visibility, String continuationToken, int maxKeys) {
        throw notConfigured();
    }
}
