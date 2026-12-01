package com.smartshop.modules.media.dto;

public record MediaAttachItem(
    Long mediaId,
    Integer displayOrder
) {
    public MediaAttachItem(Long mediaId) {
        this(mediaId, 0);
    }
}
