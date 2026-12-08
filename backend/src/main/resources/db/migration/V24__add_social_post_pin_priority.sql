-- ============================================================================
-- SmartShop Database Migration V24: Social Post Pin & Priority (ADMIN-SOCIAL-01B)
-- Extends: social_posts (is_pinned, priority_level, priority_until,
--          priority_updated_at, priority_updated_by)
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))
-- ============================================================================

ALTER TABLE social_posts
  ADD COLUMN is_pinned TINYINT(1) NOT NULL DEFAULT 0 AFTER share_count,
  ADD COLUMN priority_level INT NOT NULL DEFAULT 0 AFTER is_pinned,
  ADD COLUMN priority_until DATETIME(3) NULL AFTER priority_level,
  ADD COLUMN priority_updated_at DATETIME(3) NULL AFTER priority_until,
  ADD COLUMN priority_updated_by BIGINT NULL AFTER priority_updated_at,
  ADD KEY idx_social_posts_feed_priority (status, deleted_at, is_pinned, priority_level, priority_until, created_at, id),
  ADD CONSTRAINT fk_social_posts_priority_updated_by FOREIGN KEY (priority_updated_by) REFERENCES users(id),
  ADD CONSTRAINT chk_social_posts_priority_level CHECK (priority_level >= 0 AND priority_level <= 1000);
