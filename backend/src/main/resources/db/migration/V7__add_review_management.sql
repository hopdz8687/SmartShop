-- ============================================================================
-- SmartShop Database Migration V7: Product Review & Store Review Management
-- Alters: reviews (adds edited_at)
-- Tables: store_reviews, review_replies, review_reports, review_moderation_logs
-- Reuses: media_files, media_links (V6) via PRODUCT_REVIEW / STORE_REVIEW
-- Compatible with MySQL 8 / MariaDB 10.11 (InnoDB, DATETIME(3))
-- ============================================================================

ALTER TABLE reviews
  ADD COLUMN edited_at DATETIME(3) NULL AFTER status;

CREATE TABLE store_reviews (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  seller_order_id BIGINT NOT NULL,
  rating TINYINT UNSIGNED NOT NULL,
  comment TEXT NULL,
  status ENUM('VISIBLE','HIDDEN') NOT NULL DEFAULT 'VISIBLE',
  edited_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_store_reviews_seller_order (seller_order_id),
  KEY idx_store_reviews_store_status_created (store_id, status, created_at),
  KEY idx_store_reviews_user (user_id),
  CONSTRAINT fk_store_reviews_user FOREIGN KEY (user_id) REFERENCES users(id),
  CONSTRAINT fk_store_reviews_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT fk_store_reviews_seller_order FOREIGN KEY (seller_order_id) REFERENCES seller_orders(id),
  CONSTRAINT chk_store_reviews_rating CHECK (rating BETWEEN 1 AND 5)
) ENGINE=InnoDB;

CREATE TABLE review_replies (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  review_type ENUM('PRODUCT','STORE') NOT NULL,
  review_id BIGINT NOT NULL,
  store_id BIGINT NOT NULL,
  seller_user_id BIGINT NOT NULL,
  reply_text VARCHAR(2000) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_review_reply_target (review_type, review_id),
  KEY idx_review_replies_store (store_id),
  CONSTRAINT fk_review_replies_store FOREIGN KEY (store_id) REFERENCES stores(id),
  CONSTRAINT fk_review_replies_seller FOREIGN KEY (seller_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE review_reports (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  review_type ENUM('PRODUCT','STORE') NOT NULL,
  review_id BIGINT NOT NULL,
  reporter_user_id BIGINT NOT NULL,
  reason_code ENUM('SPAM','OFFENSIVE','FAKE_REVIEW','INAPPROPRIATE_MEDIA','OTHER') NOT NULL,
  reason_detail VARCHAR(1000) NULL,
  status ENUM('PENDING','RESOLVED_HIDDEN','DISMISSED') NOT NULL DEFAULT 'PENDING',
  handled_by_user_id BIGINT NULL,
  resolution_note VARCHAR(1000) NULL,
  handled_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_review_reports_unique_reporter (review_type, review_id, reporter_user_id),
  KEY idx_review_reports_status_created (status, created_at),
  KEY idx_review_reports_target (review_type, review_id),
  CONSTRAINT fk_review_reports_reporter FOREIGN KEY (reporter_user_id) REFERENCES users(id),
  CONSTRAINT fk_review_reports_handler FOREIGN KEY (handled_by_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

CREATE TABLE review_moderation_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  review_type ENUM('PRODUCT','STORE') NOT NULL,
  review_id BIGINT NOT NULL,
  target_author_user_id BIGINT NOT NULL,
  report_id BIGINT NULL,
  actor_user_id BIGINT NOT NULL,
  action ENUM('HIDE','UNHIDE','RESOLVE_REPORT_HIDE','DISMISS_REPORT') NOT NULL,
  review_status_before VARCHAR(20) NOT NULL,
  review_status_after VARCHAR(20) NOT NULL,
  report_status_before VARCHAR(20) NULL,
  report_status_after VARCHAR(20) NULL,
  reason VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_review_mod_logs_target_created (review_type, review_id, created_at),
  KEY idx_review_mod_logs_author_created (target_author_user_id, created_at),
  CONSTRAINT fk_review_mod_logs_author FOREIGN KEY (target_author_user_id) REFERENCES users(id),
  CONSTRAINT fk_review_mod_logs_report FOREIGN KEY (report_id) REFERENCES review_reports(id) ON DELETE SET NULL,
  CONSTRAINT fk_review_mod_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users(id)
) ENGINE=InnoDB;
