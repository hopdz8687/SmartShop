package com.smartshop.modules.chat.repository;

import com.smartshop.modules.chat.entity.MessageUserDeletion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageUserDeletionRepository extends JpaRepository<MessageUserDeletion, Long> {

    boolean existsByMessageIdAndUserId(Long messageId, Long userId);
}
