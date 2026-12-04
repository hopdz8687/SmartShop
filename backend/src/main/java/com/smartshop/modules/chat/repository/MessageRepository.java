package com.smartshop.modules.chat.repository;

import com.smartshop.modules.chat.entity.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    @Query(value = "SELECT * FROM messages WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Message> lockByIdForUpdate(@Param("id") Long id);

    @Query(value = "SELECT * FROM messages WHERE id IN (:ids) ORDER BY id ASC FOR UPDATE", nativeQuery = true)
    List<Message> lockAllByIdInOrderByIdAsc(@Param("ids") Collection<Long> ids);

    @Query("SELECT MAX(m.id) FROM Message m WHERE m.conversation.id = :conversationId")
    Optional<Long> findMaxIdByConversationId(@Param("conversationId") Long conversationId);

    @EntityGraph(attributePaths = {"sender", "senderStore"})
    Page<Message> findWithSenderByConversationId(Long conversationId, Pageable pageable);

    @EntityGraph(attributePaths = {"sender", "senderStore"})
    @Query("""
        SELECT m FROM Message m
        WHERE m.conversation.id = :conversationId
          AND (:clearedBeforeId IS NULL OR m.id > :clearedBeforeId)
          AND NOT EXISTS (
              SELECT 1 FROM MessageUserDeletion mud
              WHERE mud.message.id = m.id AND mud.user.id = :userId
          )
        """)
    Page<Message> findVisibleWithSenderByConversationId(
        @Param("conversationId") Long conversationId,
        @Param("userId") Long userId,
        @Param("clearedBeforeId") Long clearedBeforeId,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"sender", "senderStore"})
    @Query("""
        SELECT m FROM Message m
        WHERE m.id IN (
            SELECT MAX(m2.id) FROM Message m2
            WHERE m2.conversation.id IN :conversationIds
            GROUP BY m2.conversation.id
        )
        """)
    List<Message> findLatestByConversationIdIn(@Param("conversationIds") List<Long> conversationIds);

    @EntityGraph(attributePaths = {"sender", "senderStore"})
    @Query("""
        SELECT m FROM Message m
        WHERE m.id IN (
            SELECT MAX(m2.id) FROM Message m2
            JOIN ConversationParticipant cp ON cp.conversation.id = m2.conversation.id AND cp.user.id = :userId
            WHERE m2.conversation.id IN :conversationIds
              AND (cp.clearedBeforeMessageId IS NULL OR m2.id > cp.clearedBeforeMessageId)
              AND NOT EXISTS (
                  SELECT 1 FROM MessageUserDeletion mud
                  WHERE mud.message.id = m2.id AND mud.user.id = :userId
              )
            GROUP BY m2.conversation.id
        )
        """)
    List<Message> findLatestVisibleByConversationIdIn(
        @Param("userId") Long userId,
        @Param("conversationIds") List<Long> conversationIds
    );
}
