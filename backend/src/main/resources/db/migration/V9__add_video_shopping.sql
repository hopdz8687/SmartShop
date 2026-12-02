-- ============================================================================
-- SmartShop Database Migration V9: Video Shopping MVP
-- Creates: videos, video_likes, video_comments
-- Reuses: media_files, media_links (V6) via entity_type = 'VIDEO'
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))
-- ============================================================================

CREATE TABLE videos (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  product_id BIGINT NULL,
  caption VARCHAR(2000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  KEY idx_videos_feed_created_id (created_at, id),
  KEY idx_videos_user_created_id (user_id, created_at, id),
  KEY idx_videos_product (product_id),
  CONSTRAINT fk_videos_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_videos_product FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

CREATE TABLE video_likes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  video_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_video_likes_video_user (video_id, user_id),
  KEY idx_video_likes_user (user_id),
  CONSTRAINT fk_video_likes_video FOREIGN KEY (video_id) REFERENCES videos(id),
  CONSTRAINT fk_video_likes_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE video_comments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  video_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  content VARCHAR(1000) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  KEY idx_video_comments_video_created_id (video_id, created_at, id),
  KEY idx_video_comments_user (user_id),
  CONSTRAINT fk_video_comments_video FOREIGN KEY (video_id) REFERENCES videos(id),
  CONSTRAINT fk_video_comments_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;
