-- ============================================================================
-- SmartShop Database Migration V25: Admin Video Management (ADMIN-VIDEO-02A)
-- Extends: videos (is_pinned, priority_level, priority_until,
--          priority_updated_at, priority_updated_by)
-- Creates: video_moderation_logs
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))
-- ============================================================================

ALTER TABLE videos
  ADD COLUMN is_pinned TINYINT(1) NOT NULL DEFAULT 0 AFTER caption,
  ADD COLUMN priority_level INT NOT NULL DEFAULT 0 AFTER is_pinned,
  ADD COLUMN priority_until DATETIME(3) NULL AFTER priority_level,
  ADD COLUMN priority_updated_at DATETIME(3) NULL AFTER priority_until,
  ADD COLUMN priority_updated_by BIGINT NULL AFTER priority_updated_at,
  ADD KEY idx_videos_feed_priority (is_pinned, priority_level, priority_until, created_at, id),
  ADD CONSTRAINT fk_videos_priority_updated_by FOREIGN KEY (priority_updated_by) REFERENCES users(id),
  ADD CONSTRAINT chk_videos_priority_level CHECK (priority_level >= 0 AND priority_level <= 1000);

CREATE TABLE video_moderation_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  target_type VARCHAR(30) NOT NULL,
  target_id BIGINT NOT NULL,
  target_author_user_id BIGINT NOT NULL,
  actor_user_id BIGINT NOT NULL,
  action VARCHAR(40) NOT NULL,
  before_state VARCHAR(500) NULL,
  after_state VARCHAR(500) NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  KEY idx_video_mod_logs_target (target_type, target_id, created_at),
  KEY idx_video_mod_logs_actor (actor_user_id, created_at),
  CONSTRAINT fk_video_mod_logs_author FOREIGN KEY (target_author_user_id) REFERENCES users(id),
  CONSTRAINT fk_video_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;
