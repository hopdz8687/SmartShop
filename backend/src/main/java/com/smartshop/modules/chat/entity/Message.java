package com.smartshop.modules.chat.entity;

import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "messages",
    indexes = {
        @Index(name = "idx_messages_conversation_created", columnList = "conversation_id,created_at"),
        @Index(name = "idx_messages_sender", columnList = "sender_id"),
        @Index(name = "idx_messages_conv_recalled", columnList = "conversation_id,recalled_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "conversation_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_messages_conversation")
    )
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "sender_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_messages_sender")
    )
    private User sender;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender_identity_type", nullable = false, length = 20)
    @Builder.Default
    private MessageSenderIdentityType senderIdentityType = MessageSenderIdentityType.USER;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "sender_store_id",
        foreignKey = @ForeignKey(name = "fk_messages_sender_store")
    )
    private Store senderStore;

    @Column(name = "content", columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 20)
    @Builder.Default
    private MessageType messageType = MessageType.TEXT;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "recalled_at")
    private LocalDateTime recalledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "recalled_by_user_id",
        foreignKey = @ForeignKey(name = "fk_messages_recalled_by")
    )
    private User recalledByUser;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (messageType == null) messageType = MessageType.TEXT;
        if (senderIdentityType == null) {
            senderIdentityType = messageType == MessageType.SYSTEM
                ? MessageSenderIdentityType.SYSTEM
                : MessageSenderIdentityType.USER;
        }
    }
}
