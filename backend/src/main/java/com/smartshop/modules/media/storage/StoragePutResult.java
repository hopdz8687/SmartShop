package com.smartshop.modules.media.storage;

public record StoragePutResult(
    String bucket,
    String storageKey,
    String eTag
) {
}
