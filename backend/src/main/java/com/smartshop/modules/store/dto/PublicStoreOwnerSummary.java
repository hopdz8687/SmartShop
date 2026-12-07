package com.smartshop.modules.store.dto;

import com.smartshop.modules.user.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Safe public store owner summary embedded in {@link PublicStoreResponse}.
 * Never exposes private fields such as email, phone, passwordHash, or tokenVersion.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PublicStoreOwnerSummary {

    private Long userId;
    private String fullName;
    private String username;
    private String avatarUrl;

    public static PublicStoreOwnerSummary from(User user) {
        if (user == null) {
            return null;
        }
        return PublicStoreOwnerSummary.builder()
            .userId(user.getId())
            .fullName(user.getFullName())
            .username(user.getUsername())
            .avatarUrl(user.getAvatarUrl())
            .build();
    }
}
