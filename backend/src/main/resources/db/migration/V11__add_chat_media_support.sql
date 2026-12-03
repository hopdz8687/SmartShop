-- ============================================================================
-- SmartShop Database Migration V11: MSG-03 Chat Media Support
-- Alters: messages (nullable content for media-only messages, extend message_type)
-- Compatible with MariaDB 10.4.32 (XAMPP) / MySQL 8.0.16+ / InnoDB
-- ============================================================================

ALTER TABLE messages
  MODIFY COLUMN content TEXT NULL,
  MODIFY COLUMN message_type ENUM('TEXT','IMAGE','VIDEO','MEDIA','SYSTEM') NOT NULL DEFAULT 'TEXT';
