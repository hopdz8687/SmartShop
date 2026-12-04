-- ============================================================================
-- SmartShop Database Migration V13: MSG-05 Read / Unread Index
-- Alters: messages (composite index for unread count and bulk mark-read)
-- Compatible with MariaDB 10.4.32 (XAMPP) / MySQL 8.0.16+ / InnoDB
-- ============================================================================

CREATE INDEX idx_messages_conv_read_sender
  ON messages (conversation_id, read_at, sender_id, id);
