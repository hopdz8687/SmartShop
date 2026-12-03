package com.smartshop.modules.chat.dto;

import com.smartshop.modules.chat.entity.ChatIdentityType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateConversationRequest {

    private Long storeId;
    private ChatIdentityType senderIdentityType;
    private ChatIdentityType targetIdentityType;
    private Long targetId;

    public CreateConversationRequest(Long storeId) {
        this.storeId = storeId;
    }
}
