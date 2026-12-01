package com.smartshop.modules.media.storage;

import java.time.Instant;

public record StorageObjectSummary(
    String storageKey,
    Instant lastModified,
    long sizeBytes
) {
}
