package com.smartshop.modules.media.storage;

import com.smartshop.modules.media.entity.MediaVisibility;
import lombok.Builder;
import lombok.Getter;

import java.io.InputStream;
import java.util.Map;

@Getter
@Builder
public class StoragePutRequest {

    private final MediaVisibility visibility;
    private final String storageKey;
    private final InputStream inputStream;
    private final long contentLength;
    private final String contentType;
    private final Map<String, String> metadata;
}
