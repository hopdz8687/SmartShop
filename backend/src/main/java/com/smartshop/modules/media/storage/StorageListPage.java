package com.smartshop.modules.media.storage;

import java.util.List;

public record StorageListPage(
    List<StorageObjectSummary> objects,
    String nextContinuationToken,
    boolean truncated
) {
}
