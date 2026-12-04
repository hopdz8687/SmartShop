package com.smartshop.modules.chat.dto;

import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.entity.MessageSenderIdentityType;
import com.smartshop.modules.chat.entity.MessageType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class MessageResponse {

    private Long id;
    private Long conversationId;
    private Long senderId;
    private String senderName;
    private String senderAvatarUrl;
    private MessageSenderIdentityType senderIdentityType;
    private Long senderStoreId;
    private String senderDisplayName;
    private String senderIdentityAvatarUrl;
    private String content;
    private MessageType messageType;
    private boolean recalled;
    private LocalDateTime recalledAt;
    private LocalDateTime readAt;
    private boolean read;
    @Builder.Default
    private List<ChatMediaItemDto> media = List.of();
    private LocalDateTime createdAt;

    public static MessageResponse from(Message message) {
        return from(message, List.of());
    }

    public static MessageResponse from(Message message, List<ChatMediaItemDto> media) {
        boolean isStore = message.getSenderIdentityType() == MessageSenderIdentityType.STORE
            && message.getSenderStore() != null;

        String displayName = isStore
            ? message.getSenderStore().getStoreName()
            : message.getSender().getFullName();
        String identityAvatar = isStore
            ? message.getSenderStore().getLogoUrl()
            : message.getSender().getAvatarUrl();

        boolean isRecalled = message.getRecalledAt() != null;
        LocalDateTime effectiveReadAt = isRecalled ? null : message.getReadAt();

        return MessageResponse.builder()
            .id(message.getId())
            .conversationId(message.getConversation().getId())
            .senderId(message.getSender().getId())
            .senderName(message.getSender().getFullName())
            .senderAvatarUrl(message.getSender().getAvatarUrl())
            .senderIdentityType(message.getSenderIdentityType())
            .senderStoreId(isStore ? message.getSenderStore().getId() : null)
            .senderDisplayName(displayName)
            .senderIdentityAvatarUrl(identityAvatar)
            .content(isRecalled ? null : message.getContent())
            .messageType(message.getMessageType())
            .recalled(isRecalled)
            .recalledAt(message.getRecalledAt())
            .readAt(effectiveReadAt)
            .read(effectiveReadAt != null)
            .media(isRecalled ? List.of() : (media != null ? media : List.of()))
            .createdAt(message.getCreatedAt())
            .build();
    }
}
