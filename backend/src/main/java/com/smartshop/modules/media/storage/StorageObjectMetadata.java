package com.smartshop.modules.media.storage;

public record StorageObjectMetadata(
    String bucket,
    String storageKey,
    long contentLength,
    String contentType,
    String eTag
) {
}
