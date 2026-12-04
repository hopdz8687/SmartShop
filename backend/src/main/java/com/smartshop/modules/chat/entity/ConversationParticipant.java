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
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "conversation_participants",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_conv_participant_slot", columnNames = {"conversation_id", "participant_slot"}),
        @UniqueConstraint(name = "uk_conv_participant_key", columnNames = {"conversation_id", "participant_key"})
    },
    indexes = {
        @Index(name = "idx_conv_participants_user", columnList = "user_id,conversation_id"),
        @Index(name = "idx_conv_participants_store", columnList = "store_id,conversation_id"),
        @Index(name = "idx_conv_part_user_deleted", columnList = "user_id,deleted_at,conversation_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConversationParticipant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "conversation_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_conv_participants_conv")
    )
    private Conversation conversation;

    @Column(name = "participant_slot", nullable = false, columnDefinition = "TINYINT")
    private Integer participantSlot;

    @Enumerated(EnumType.STRING)
    @Column(name = "identity_type", nullable = false, length = 20)
    private ChatIdentityType identityType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_conv_participants_user")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "store_id",
        foreignKey = @ForeignKey(name = "fk_conv_participants_store")
    )
    private Store store;

    @Column(name = "participant_key", nullable = false, length = 64)
    private String participantKey;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "cleared_before_message_id")
    private Long clearedBeforeMessageId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (participantKey == null && identityType != null) {
            participantKey = buildParticipantKey(
                identityType,
                user != null ? user.getId() : null,
                store != null ? store.getId() : null
            );
        }
    }

    public static String buildParticipantKey(ChatIdentityType type, Long userId, Long storeId) {
        if (type == ChatIdentityType.STORE) {
            return "STORE:" + storeId;
        }
        return "USER:" + userId;
    }
}
