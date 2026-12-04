-- ============================================================================
-- SmartShop Database Migration V12: MSG-04 Message Delete, Recall & Conv Delete
-- Creates: message_user_deletions
-- Alters: messages (recalled_at, recalled_by_user_id)
--         conversation_participants (deleted_at, cleared_before_message_id)
-- Compatible with MariaDB 10.4.32 (XAMPP) / MySQL 8.0.16+ / InnoDB
-- ============================================================================

CREATE TABLE message_user_deletions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  message_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  deleted_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_msg_user_deletion (message_id, user_id),
  KEY idx_msg_user_del_user_msg (user_id, message_id),
  CONSTRAINT fk_msg_user_del_message FOREIGN KEY (message_id) REFERENCES messages(id),
  CONSTRAINT fk_msg_user_del_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE messages
  ADD COLUMN recalled_at DATETIME(3) NULL AFTER read_at,
  ADD COLUMN recalled_by_user_id BIGINT NULL AFTER recalled_at,
  ADD CONSTRAINT fk_messages_recalled_by FOREIGN KEY (recalled_by_user_id) REFERENCES users(id),
  ADD KEY idx_messages_conv_recalled (conversation_id, recalled_at);

ALTER TABLE conversation_participants
  ADD COLUMN deleted_at DATETIME(3) NULL AFTER participant_key,
  ADD COLUMN cleared_before_message_id BIGINT NULL AFTER deleted_at,
  ADD KEY idx_conv_part_user_deleted (user_id, deleted_at, conversation_id);
