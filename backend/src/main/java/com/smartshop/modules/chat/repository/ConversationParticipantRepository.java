package com.smartshop.modules.chat.repository;

import com.smartshop.modules.chat.entity.ConversationParticipant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConversationParticipantRepository extends JpaRepository<ConversationParticipant, Long> {

    @EntityGraph(attributePaths = {"user", "store"})
    List<ConversationParticipant> findWithIdentitiesByConversationIdOrderByParticipantSlotAsc(Long conversationId);

    @Query(
        value = "SELECT * FROM conversation_participants WHERE conversation_id = :conversationId ORDER BY participant_slot ASC FOR UPDATE",
        nativeQuery = true
    )
    List<ConversationParticipant> lockByConversationIdOrderBySlotAsc(@Param("conversationId") Long conversationId);

    @EntityGraph(attributePaths = {"user", "store"})
    List<ConversationParticipant> findWithIdentitiesByConversationIdInOrderByConversationIdAscParticipantSlotAsc(
        List<Long> conversationIds
    );

    @Query(
        value = """
            SELECT DISTINCT c.id
            FROM Conversation c
            JOIN ConversationParticipant cp ON cp.conversation.id = c.id
            LEFT JOIN cp.store s
            WHERE cp.user.id = :userId
              AND cp.deletedAt IS NULL
              AND (cp.identityType = com.smartshop.modules.chat.entity.ChatIdentityType.USER
                   OR (s IS NOT NULL AND s.deletedAt IS NULL))
            ORDER BY c.updatedAt DESC, c.id DESC
            """,
        countQuery = """
            SELECT COUNT(DISTINCT c.id)
            FROM Conversation c
            JOIN ConversationParticipant cp ON cp.conversation.id = c.id
            LEFT JOIN cp.store s
            WHERE cp.user.id = :userId
              AND cp.deletedAt IS NULL
              AND (cp.identityType = com.smartshop.modules.chat.entity.ChatIdentityType.USER
                   OR (s IS NOT NULL AND s.deletedAt IS NULL))
            """
    )
    Page<Long> findMemberConversationIds(@Param("userId") Long userId, Pageable pageable);

    @Query("""
        SELECT COUNT(cp) > 0
        FROM ConversationParticipant cp
        LEFT JOIN cp.store s
        WHERE cp.conversation.id = :conversationId
          AND cp.user.id = :userId
          AND (cp.identityType = com.smartshop.modules.chat.entity.ChatIdentityType.USER
               OR (s IS NOT NULL AND s.deletedAt IS NULL))
        """)
    boolean existsActiveMember(
        @Param("conversationId") Long conversationId,
        @Param("userId") Long userId
    );

    @Query("""
        SELECT COUNT(cp) > 0
        FROM ConversationParticipant cp
        LEFT JOIN cp.store s
        WHERE cp.conversation.id = :conversationId
          AND cp.user.id = :userId
          AND cp.deletedAt IS NULL
          AND (cp.identityType = com.smartshop.modules.chat.entity.ChatIdentityType.USER
               OR (s IS NOT NULL AND s.deletedAt IS NULL))
        """)
    boolean existsActiveVisibleMember(
        @Param("conversationId") Long conversationId,
        @Param("userId") Long userId
    );
}
