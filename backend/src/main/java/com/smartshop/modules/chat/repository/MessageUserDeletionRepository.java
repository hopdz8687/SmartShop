package com.smartshop.modules.chat.repository;

import com.smartshop.modules.chat.entity.MessageUserDeletion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface MessageUserDeletionRepository extends JpaRepository<MessageUserDeletion, Long> {

    boolean existsByMessageIdAndUserId(Long messageId, Long userId);

    @Modifying
    @Query(
        value = "INSERT IGNORE INTO message_user_deletions (message_id, user_id, deleted_at) VALUES (:messageId, :userId, :deletedAt)",
        nativeQuery = true
    )
    int insertIgnore(
        @Param("messageId") Long messageId,
        @Param("userId") Long userId,
        @Param("deletedAt") LocalDateTime deletedAt
    );
}
