package com.smartshop.modules.profile.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserFollowStatusResponse {

    private Long targetUserId;
    private boolean followingByMe;
    private long followerCount;
}
