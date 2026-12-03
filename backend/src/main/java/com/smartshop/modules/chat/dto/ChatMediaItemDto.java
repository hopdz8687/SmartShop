package com.smartshop.modules.chat.dto;

import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaType;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ChatMediaItemDto {

    private Long mediaId;
    private MediaType mediaType;
    private String mimeType;
    private String originalFilename;
    private Long sizeBytes;
    private Integer displayOrder;

    public static ChatMediaItemDto from(MediaLink link) {
        MediaFile media = link.getMedia();
        return ChatMediaItemDto.builder()
            .mediaId(media.getId())
            .mediaType(media.getMediaType())
            .mimeType(media.getMimeType())
            .originalFilename(media.getOriginalFilename())
            .sizeBytes(media.getSizeBytes())
            .displayOrder(link.getDisplayOrder())
            .build();
    }
}
