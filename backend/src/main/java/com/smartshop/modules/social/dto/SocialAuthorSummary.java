package com.smartshop.modules.social.dto;

import com.smartshop.modules.user.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Builder
public class SocialAuthorSummary {

    private final Long id;
    private final String fullName;
    private final String avatarUrl;

    public static SocialAuthorSummary from(User user) {
        return SocialAuthorSummary.builder()
            .id(user.getId())
            .fullName(user.getFullName())
            .avatarUrl(user.getAvatarUrl())
            .build();
    }
}
