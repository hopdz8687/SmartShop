package com.smartshop.modules.profile.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Safe public user item for followers/following lists. Never exposes PII.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserFollowListItemResponse {

    private Long id;
    private String fullName;
    private String username;
    private String avatarUrl;
    private boolean followingByMe;

    @JsonProperty("isOwnProfile")
    private boolean isOwnProfile;
}
