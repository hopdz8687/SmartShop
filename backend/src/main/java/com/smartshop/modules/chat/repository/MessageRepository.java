package com.smartshop.modules.chat.repository;

import com.smartshop.modules.chat.entity.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    @Query(value = "SELECT * FROM messages WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Message> lockByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"sender", "senderStore"})
    Page<Message> findWithSenderByConversationId(Long conversationId, Pageable pageable);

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
}
