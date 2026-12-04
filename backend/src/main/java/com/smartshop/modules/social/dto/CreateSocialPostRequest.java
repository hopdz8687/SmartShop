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
public class CreateSocialPostRequest {

    private String content;
    private List<Long> mediaIds;
    private List<Long> productIds;
}
