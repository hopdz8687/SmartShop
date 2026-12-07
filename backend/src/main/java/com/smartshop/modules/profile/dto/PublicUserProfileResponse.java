package com.smartshop.modules.profile.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Public social profile DTO. Never exposes PII such as email, phone, passwordHash, or tokenVersion.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PublicUserProfileResponse {

    private Long id;
    private String fullName;
    private String username;
    private String avatarUrl;
    private String bio;
    private long postCount;
    private long videoCount;
    private long followerCount;
    private long followingCount;
    private boolean followingByMe;

    @JsonProperty("isOwnProfile")
    private boolean isOwnProfile;

    /**
     * True only when the current authenticated viewer is eligible to start a 1-1 USER conversation
     * with the target profile (authenticated CUSTOMER/SELLER/ADMIN and not viewing own profile).
     */
    private boolean canMessage;
    private PublicUserStoreSummary store;
    private LocalDateTime createdAt;
}
