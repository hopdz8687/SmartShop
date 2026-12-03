package com.smartshop.modules.chat.dto;

import com.smartshop.modules.chat.entity.ChatIdentityType;
import com.smartshop.modules.chat.entity.ConversationParticipant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConversationParticipantDto {

    private ChatIdentityType identityType;
    private Long userId;
    private Long storeId;
    private String displayName;
    private String avatarUrl;
    private String identityLabel;

    public static ConversationParticipantDto from(ConversationParticipant participant) {
        if (participant == null) {
            return null;
        }
        boolean isStore = participant.getIdentityType() == ChatIdentityType.STORE && participant.getStore() != null;
        return ConversationParticipantDto.builder()
            .identityType(participant.getIdentityType())
            .userId(participant.getUser().getId())
            .storeId(isStore ? participant.getStore().getId() : null)
            .displayName(isStore ? participant.getStore().getStoreName() : participant.getUser().getFullName())
            .avatarUrl(isStore ? participant.getStore().getLogoUrl() : participant.getUser().getAvatarUrl())
            .identityLabel(isStore ? "Cửa hàng" : "Cá nhân")
            .build();
    }
}
