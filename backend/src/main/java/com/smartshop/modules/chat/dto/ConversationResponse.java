package com.smartshop.modules.chat.dto;

import com.smartshop.modules.chat.entity.Conversation;
import com.smartshop.modules.chat.entity.ConversationStatus;
import com.smartshop.modules.chat.entity.Message;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class ConversationResponse {

    private Long id;
    private Long customerId;
    private String customerName;
    private String customerAvatarUrl;
    private Long storeId;
    private String storeName;
    private String storeLogoUrl;
    private ConversationStatus status;
    private String lastMessageContent;
    private LocalDateTime lastMessageAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static ConversationResponse from(Conversation conversation, Message lastMessage) {
        return ConversationResponse.builder()
            .id(conversation.getId())
            .customerId(conversation.getCustomer().getId())
            .customerName(conversation.getCustomer().getFullName())
            .customerAvatarUrl(conversation.getCustomer().getAvatarUrl())
            .storeId(conversation.getStore().getId())
            .storeName(conversation.getStore().getStoreName())
            .storeLogoUrl(conversation.getStore().getLogoUrl())
            .status(conversation.getStatus())
            .lastMessageContent(lastMessage != null ? lastMessage.getContent() : null)
            .lastMessageAt(lastMessage != null ? lastMessage.getCreatedAt() : null)
            .createdAt(conversation.getCreatedAt())
            .updatedAt(conversation.getUpdatedAt())
            .build();
    }
}
