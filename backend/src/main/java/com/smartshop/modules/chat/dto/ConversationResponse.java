package com.smartshop.modules.chat.dto;

import com.smartshop.modules.chat.entity.ChatIdentityType;
import com.smartshop.modules.chat.entity.Conversation;
import com.smartshop.modules.chat.entity.ConversationParticipant;
import com.smartshop.modules.chat.entity.ConversationStatus;
import com.smartshop.modules.chat.entity.Message;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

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
    private ConversationParticipantDto myParticipant;
    private ConversationParticipantDto counterparty;
    private ConversationStatus status;
    private String lastMessageContent;
    private LocalDateTime lastMessageAt;
    private long unreadCount;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static ConversationResponse from(
        Conversation conversation,
        List<ConversationParticipant> participants,
        Long currentUserId,
        Message lastMessage
    ) {
        return from(conversation, participants, currentUserId, lastMessage, 0L);
    }

    public static ConversationResponse from(
        Conversation conversation,
        List<ConversationParticipant> participants,
        Long currentUserId,
        Message lastMessage,
        long unreadCount
    ) {
        ConversationParticipant myPart = null;
        ConversationParticipant otherPart = null;
        if (participants != null) {
            for (ConversationParticipant p : participants) {
                if (myPart == null && p.getUser().getId().equals(currentUserId)) {
                    myPart = p;
                } else {
                    otherPart = p;
                }
            }
        }

        ConversationParticipant userPart = null;
        ConversationParticipant storePart = null;
        if (participants != null && participants.size() == 2) {
            ConversationParticipant p0 = participants.get(0);
            ConversationParticipant p1 = participants.get(1);
            if (p0.getIdentityType() == ChatIdentityType.USER && p1.getIdentityType() == ChatIdentityType.STORE) {
                userPart = p0;
                storePart = p1;
            } else if (p1.getIdentityType() == ChatIdentityType.USER && p0.getIdentityType() == ChatIdentityType.STORE) {
                userPart = p1;
                storePart = p0;
            }
        }

        Long legacyCustomerId = userPart != null
            ? userPart.getUser().getId()
            : (conversation.getCustomer() != null ? conversation.getCustomer().getId() : null);
        String legacyCustomerName = userPart != null
            ? userPart.getUser().getFullName()
            : (conversation.getCustomer() != null ? conversation.getCustomer().getFullName() : null);
        String legacyCustomerAvatar = userPart != null
            ? userPart.getUser().getAvatarUrl()
            : (conversation.getCustomer() != null ? conversation.getCustomer().getAvatarUrl() : null);

        Long legacyStoreId = storePart != null && storePart.getStore() != null
            ? storePart.getStore().getId()
            : (conversation.getStore() != null ? conversation.getStore().getId() : null);
        String legacyStoreName = storePart != null && storePart.getStore() != null
            ? storePart.getStore().getStoreName()
            : (conversation.getStore() != null ? conversation.getStore().getStoreName() : null);
        String legacyStoreLogo = storePart != null && storePart.getStore() != null
            ? storePart.getStore().getLogoUrl()
            : (conversation.getStore() != null ? conversation.getStore().getLogoUrl() : null);

        return ConversationResponse.builder()
            .id(conversation.getId())
            .customerId(legacyCustomerId)
            .customerName(legacyCustomerName)
            .customerAvatarUrl(legacyCustomerAvatar)
            .storeId(legacyStoreId)
            .storeName(legacyStoreName)
            .storeLogoUrl(legacyStoreLogo)
            .myParticipant(ConversationParticipantDto.from(myPart))
            .counterparty(ConversationParticipantDto.from(otherPart))
            .status(conversation.getStatus())
            .lastMessageContent(resolveLastMessagePreview(lastMessage))
            .lastMessageAt(lastMessage != null ? lastMessage.getCreatedAt() : null)
            .unreadCount(Math.max(0L, unreadCount))
            .createdAt(conversation.getCreatedAt())
            .updatedAt(conversation.getUpdatedAt())
            .build();
    }

    private static String resolveLastMessagePreview(Message lastMessage) {
        if (lastMessage == null) {
            return null;
        }
        if (lastMessage.getRecalledAt() != null) {
            return "[Tin nhắn đã được thu hồi]";
        }
        String content = lastMessage.getContent();
        if (content != null && !content.isBlank()) {
            return content;
        }
        if (lastMessage.getMessageType() == null) {
            return null;
        }
        return switch (lastMessage.getMessageType()) {
            case IMAGE -> "[Hình ảnh]";
            case VIDEO -> "[Video]";
            case MEDIA -> "[Tệp đính kèm]";
            default -> content;
        };
    }
}
