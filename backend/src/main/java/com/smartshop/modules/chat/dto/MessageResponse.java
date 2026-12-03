package com.smartshop.modules.chat.dto;

import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.entity.MessageType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class MessageResponse {

    private Long id;
    private Long conversationId;
    private Long senderId;
    private String senderName;
    private String senderAvatarUrl;
    private String content;
    private MessageType messageType;
    private LocalDateTime createdAt;

    public static MessageResponse from(Message message) {
        return MessageResponse.builder()
            .id(message.getId())
            .conversationId(message.getConversation().getId())
            .senderId(message.getSender().getId())
            .senderName(message.getSender().getFullName())
            .senderAvatarUrl(message.getSender().getAvatarUrl())
            .content(message.getContent())
            .messageType(message.getMessageType())
            .createdAt(message.getCreatedAt())
            .build();
    }
}
