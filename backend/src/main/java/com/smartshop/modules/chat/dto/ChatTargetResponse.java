package com.smartshop.modules.chat.dto;

import com.smartshop.modules.chat.entity.ChatIdentityType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatTargetResponse {

    private ChatIdentityType identityType;
    private Long targetId;
    private String displayName;
    private String avatarUrl;
    private String identityLabel;
    private String roleLabel;
}
