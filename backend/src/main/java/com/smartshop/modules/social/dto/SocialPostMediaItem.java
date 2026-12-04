package com.smartshop.modules.social.dto;

import com.smartshop.modules.media.entity.MediaType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Builder
public class SocialPostMediaItem {

    private final Long mediaId;
    private final MediaType mediaType;
    private final String mimeType;
    private final String url;
    private final int displayOrder;
}
