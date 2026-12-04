package com.smartshop.modules.social.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateSocialPostRequest {

    private String content;

    /**
     * When null (omitted), existing attached media links are preserved as-is.
     * When non-null (including empty list), media links are diffed against this ordered list.
     */
    private List<Long> mediaIds;

    /**
     * When null (omitted), existing tagged products are preserved as-is.
     * When non-null (including empty list), tagged products are synced to this ordered list.
     */
    private List<Long> productIds;
}
