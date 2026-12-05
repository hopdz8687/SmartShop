-- ============================================================================
-- SmartShop Database Migration V15: Social Upgrade Foundation
-- Adds: social_comment_reactions, video_comment_likes
-- Extends: video_comments (single-level parent_comment_id, depth)
-- Media: reuses media_files & media_links (V6) via SOCIAL_COMMENT, VIDEO_COMMENT
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))
-- ============================================================================

CREATE TABLE social_comment_reactions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  comment_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  reaction_type VARCHAR(20) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_social_comment_reaction_comment_user (comment_id, user_id),
  KEY idx_social_comment_reaction_comment_type (comment_id, reaction_type),
  KEY idx_social_comment_reaction_user (user_id),
  CONSTRAINT fk_social_comment_reaction_comment FOREIGN KEY (comment_id) REFERENCES social_comments(id),
  CONSTRAINT fk_social_comment_reaction_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE video_comment_likes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  comment_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_video_comment_likes_comment_user (comment_id, user_id),
  KEY idx_video_comment_likes_user (user_id),
  CONSTRAINT fk_video_comment_likes_comment FOREIGN KEY (comment_id) REFERENCES video_comments(id),
  CONSTRAINT fk_video_comment_likes_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;

ALTER TABLE video_comments
  ADD COLUMN parent_comment_id BIGINT NULL AFTER user_id,
  ADD COLUMN depth INT NOT NULL DEFAULT 0 AFTER parent_comment_id,
  ADD KEY idx_video_comments_roots (video_id, parent_comment_id, created_at, id),
  ADD KEY idx_video_comments_parent (parent_comment_id, created_at, id),
  ADD CONSTRAINT fk_video_comments_parent FOREIGN KEY (parent_comment_id) REFERENCES video_comments(id),
  ADD CONSTRAINT chk_video_comments_depth CHECK (depth IN (0, 1));
