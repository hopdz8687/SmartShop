-- ============================================================================
-- SmartShop Database Migration V14: Social Feed (SOCIAL-01 Foundation)
-- Creates: social_posts, social_post_products, social_post_reactions,
--          social_post_shares, social_reports, social_moderation_logs,
--          social_comments
-- Reuses: users, products, media_files, media_links
-- Compatible with MariaDB 10.4.32 / MySQL 8 (InnoDB, DATETIME(3))
-- ============================================================================

CREATE TABLE social_posts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  author_user_id BIGINT NOT NULL,
  content TEXT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
  reaction_count INT NOT NULL DEFAULT 0,
  comment_count INT NOT NULL DEFAULT 0,
  share_count INT NOT NULL DEFAULT 0,
  edited_at DATETIME(3) NULL,
  deleted_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  KEY idx_social_posts_feed (status, created_at, id),
  KEY idx_social_posts_author (author_user_id, status, created_at, id),
  CONSTRAINT fk_social_posts_author FOREIGN KEY (author_user_id) REFERENCES users(id),
  CONSTRAINT chk_social_posts_counts CHECK (reaction_count >= 0 AND comment_count >= 0 AND share_count >= 0)
) ENGINE=InnoDB;

CREATE TABLE social_post_products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  post_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  display_order INT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_social_post_product (post_id, product_id),
  KEY idx_social_post_products_post_order (post_id, display_order, id),
  KEY idx_social_post_products_product (product_id),
  CONSTRAINT fk_social_post_products_post FOREIGN KEY (post_id) REFERENCES social_posts(id),
  CONSTRAINT fk_social_post_products_product FOREIGN KEY (product_id) REFERENCES products(id)
) ENGINE=InnoDB;

CREATE TABLE social_post_reactions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  post_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  reaction_type VARCHAR(20) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_social_reaction_post_user (post_id, user_id),
  KEY idx_social_reaction_post_type (post_id, reaction_type),
  KEY idx_social_reaction_user (user_id),
  CONSTRAINT fk_social_reaction_post FOREIGN KEY (post_id) REFERENCES social_posts(id),
  CONSTRAINT fk_social_reaction_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE social_post_shares (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  post_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  share_channel VARCHAR(30) NOT NULL DEFAULT 'INTERNAL_LINK',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  KEY idx_social_shares_post_user_created (post_id, user_id, created_at),
  CONSTRAINT fk_social_shares_post FOREIGN KEY (post_id) REFERENCES social_posts(id),
  CONSTRAINT fk_social_shares_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE social_reports (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  target_type VARCHAR(20) NOT NULL,
  target_id BIGINT NOT NULL,
  reporter_user_id BIGINT NOT NULL,
  reason_code VARCHAR(40) NOT NULL,
  reason_detail VARCHAR(1000) NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
  handled_by_user_id BIGINT NULL,
  resolution_note VARCHAR(1000) NULL,
  handled_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  UNIQUE KEY uk_social_report_unique_reporter (target_type, target_id, reporter_user_id),
  KEY idx_social_reports_status_created (status, created_at),
  KEY idx_social_reports_target (target_type, target_id),
  CONSTRAINT fk_social_reports_reporter FOREIGN KEY (reporter_user_id) REFERENCES users(id),
  CONSTRAINT fk_social_reports_handler FOREIGN KEY (handled_by_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE social_moderation_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  target_type VARCHAR(20) NOT NULL,
  target_id BIGINT NOT NULL,
  target_author_user_id BIGINT NOT NULL,
  report_id BIGINT NULL,
  actor_user_id BIGINT NOT NULL,
  action VARCHAR(40) NOT NULL,
  status_before VARCHAR(20) NOT NULL,
  status_after VARCHAR(20) NOT NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

  KEY idx_social_mod_logs_target (target_type, target_id, created_at),
  KEY idx_social_mod_logs_actor (actor_user_id, created_at),
  CONSTRAINT fk_social_mod_logs_author FOREIGN KEY (target_author_user_id) REFERENCES users(id),
  CONSTRAINT fk_social_mod_logs_report FOREIGN KEY (report_id) REFERENCES social_reports(id) ON DELETE SET NULL,
  CONSTRAINT fk_social_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE social_comments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  post_id BIGINT NOT NULL,
  root_comment_id BIGINT NULL,
  parent_comment_id BIGINT NULL,
  depth INT NOT NULL DEFAULT 0,
  author_user_id BIGINT NOT NULL,
  content VARCHAR(2000) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'VISIBLE',
  hidden_by_log_id BIGINT NULL,
  edited_at DATETIME(3) NULL,
  deleted_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),

  KEY idx_social_comments_roots (post_id, parent_comment_id, status, created_at, id),
  KEY idx_social_comments_children (parent_comment_id, status, created_at, id),
  KEY idx_social_comments_tree (root_comment_id, status, depth, created_at, id),
  KEY idx_social_comments_hidden_batch (hidden_by_log_id, status),
  KEY idx_social_comments_author (author_user_id),
  CONSTRAINT fk_social_comments_post FOREIGN KEY (post_id) REFERENCES social_posts(id),
  CONSTRAINT fk_social_comments_root FOREIGN KEY (root_comment_id) REFERENCES social_comments(id),
  CONSTRAINT fk_social_comments_parent FOREIGN KEY (parent_comment_id) REFERENCES social_comments(id),
  CONSTRAINT fk_social_comments_author FOREIGN KEY (author_user_id) REFERENCES users(id),
  CONSTRAINT fk_social_comments_hidden_log FOREIGN KEY (hidden_by_log_id) REFERENCES social_moderation_logs(id),
  CONSTRAINT chk_social_comments_depth CHECK (depth >= 0)
) ENGINE=InnoDB;
